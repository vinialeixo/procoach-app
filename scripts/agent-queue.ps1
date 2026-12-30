<#
.SYNOPSIS
    ProCoach Agent Queue CLI — lista, reivindica (claim) e libera issues ready-for-agent do GitHub.

.DESCRIPTION
    Usa o GitHub CLI (gh) para consultar a fila de issues do repositorio com base em:
    - state = open
    - label = ready-for-agent (configuravel)
    - sem bloqueadores abertos (issue_dependencies_summary.blocked_by == 0)
    - sem label in-progress (para evitar que dois agentes peguem a mesma issue)

.EXAMPLE
    .\scripts\agent-queue.ps1 list
    .\scripts\agent-queue.ps1 list -Limit 5 -Json
    .\scripts\agent-queue.ps1 claim -Issue 42
    .\scripts\agent-queue.ps1 release -Issue 42 -Reason "Bloqueada por definicao de contrato"
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidateSet('list', 'claim', 'release')]
    [string]$Action,

    [int]$Issue,

    [int]$Limit = 10,

    [string]$Label = 'ready-for-agent',

    [string]$InProgressLabel = 'in-progress',

    [string]$Reason = '',

    [switch]$Json,

    [switch]$IncludeInProgress,

    [switch]$DryRun
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Assert-GhAvailable {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
        throw "GitHub CLI ('gh') nao encontrado no PATH. Instale e autentique com 'gh auth login'."
    }
}

function Invoke-Gh {
    param([string[]]$Arguments)
    $prevPref = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & gh @Arguments 2>$null
        $code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $prevPref
    }
    return [PSCustomObject]@{
        ExitCode = $code
        Output   = ($output -join "`n")
    }
}

function Get-RepoNameWithOwner {
    $res = Invoke-Gh -Arguments @('repo', 'view', '--json', 'nameWithOwner', '--jq', '.nameWithOwner')
    if ($res.ExitCode -ne 0 -or [string]::IsNullOrWhiteSpace($res.Output)) {
        throw "Nao foi possivel identificar o repositorio GitHub atual via 'gh repo view'. Verifique 'gh auth status'."
    }
    return $res.Output.Trim()
}

function Get-OpenBlockerCount {
    param(
        [string]$Repo,
        [int]$IssueNumber
    )
    $res = Invoke-Gh -Arguments @('api', "repos/$Repo/issues/$IssueNumber", '--jq', '.issue_dependencies_summary.blocked_by // 0')
    if ($res.ExitCode -ne 0 -or [string]::IsNullOrWhiteSpace($res.Output)) {
        return 0
    }
    $count = 0
    if ([int]::TryParse($res.Output.Trim(), [ref]$count)) {
        return $count
    }
    return 0
}

function ConvertTo-BranchSlug {
    param([string]$Title)
    $normalized = $Title.Normalize([Text.NormalizationForm]::FormD)
    $sb = New-Object System.Text.StringBuilder
    foreach ($ch in $normalized.ToCharArray()) {
        if ([Globalization.CharUnicodeInfo]::GetUnicodeCategory($ch) -ne [Globalization.UnicodeCategory]::NonSpacingMark) {
            [void]$sb.Append($ch)
        }
    }
    $slug = $sb.ToString().ToLowerInvariant()
    $slug = [Regex]::Replace($slug, '[^a-z0-9]+', '-').Trim('-')
    if ($slug.Length -gt 48) {
        $slug = $slug.Substring(0, 48).TrimEnd('-')
    }
    if ([string]::IsNullOrWhiteSpace($slug)) {
        return 'task'
    }
    return $slug
}

function Ensure-LabelExists {
    param([string]$LabelName)
    $res = Invoke-Gh -Arguments @('label', 'list', '--search', $LabelName, '--json', 'name', '--jq', '.[].name')
    if ($res.ExitCode -eq 0 -and ($res.Output -split "`n" | ForEach-Object { $_.Trim() }) -contains $LabelName) {
        return
    }
    if (-not $DryRun) {
        Invoke-Gh -Arguments @('label', 'create', $LabelName, '--color', 'FBCA04', '--description', 'Issue atualmente em execucao por um agente') | Out-Null
    }
}

Assert-GhAvailable
$repo = Get-RepoNameWithOwner

switch ($Action) {
    'list' {
        $res = Invoke-Gh -Arguments @(
            'issue', 'list',
            '--state', 'open',
            '--label', $Label,
            '--limit', '50',
            '--json', 'number,title,labels,assignees,url'
        )

        if ($res.ExitCode -ne 0) {
            throw "Falha ao listar issues via 'gh issue list'."
        }

        $issues = @()
        if (-not [string]::IsNullOrWhiteSpace($res.Output)) {
            $parsed = $res.Output | ConvertFrom-Json
            if ($null -ne $parsed) {
                $issues = $parsed
            }
        }
        $results = @()

        foreach ($item in $issues) {
            $labelNames = @($item.labels | ForEach-Object { $_.name })
            $isInProgress = $labelNames -contains $InProgressLabel

            if ($isInProgress -and -not $IncludeInProgress) {
                continue
            }

            $openBlockers = Get-OpenBlockerCount -Repo $repo -IssueNumber ([int]$item.number)
            if ($openBlockers -gt 0) {
                continue
            }

            $assignees = @($item.assignees | ForEach-Object { $_.login })
            $slug = ConvertTo-BranchSlug -Title $item.title

            $results += [PSCustomObject]@{
                number          = [int]$item.number
                title           = $item.title
                labels          = $labelNames
                assignees       = $assignees
                inProgress      = $isInProgress
                openBlockers    = $openBlockers
                suggestedBranch = "feat/issue-$($item.number)-$slug"
                url             = $item.url
            }

            if ($results.Count -ge $Limit) {
                break
            }
        }

        if ($Json) {
            if ($results.Count -eq 0) {
                '[]'
            }
            else {
                ConvertTo-Json -InputObject @($results) -Depth 5
            }
        }
        elseif ($results.Count -eq 0) {
            Write-Host "Nenhuma issue aberta e desbloqueada encontrada com a label '$Label'." -ForegroundColor Yellow
        }
        else {
            $results | Select-Object number, title, @{Name='labels'; Expression={$_.labels -join ', '}}, suggestedBranch | Format-Table -AutoSize
        }
    }

    'claim' {
        if ($Issue -le 0) {
            throw "Informe -Issue <numero> para reivindicar uma issue."
        }

        $res = Invoke-Gh -Arguments @('issue', 'view', "$Issue", '--json', 'number,title,state,body,labels,assignees,comments,url')
        if ($res.ExitCode -ne 0 -or [string]::IsNullOrWhiteSpace($res.Output)) {
            throw "Nao foi possivel ler a issue #$Issue."
        }

        $issueObj = $res.Output | ConvertFrom-Json
        if ($issueObj.state -ne 'OPEN') {
            throw "A issue #$Issue nao esta aberta (state=$($issueObj.state))."
        }

        $labelNames = @($issueObj.labels | ForEach-Object { $_.name })
        if ($labelNames -contains $InProgressLabel) {
            throw "A issue #$Issue ja esta marcada com '$InProgressLabel'."
        }

        $openBlockers = Get-OpenBlockerCount -Repo $repo -IssueNumber $Issue
        if ($openBlockers -gt 0) {
            throw "A issue #$Issue ainda possui $openBlockers bloqueador(es) aberto(s)."
        }

        Ensure-LabelExists -LabelName $InProgressLabel

        if (-not $DryRun) {
            $editRes = Invoke-Gh -Arguments @('issue', 'edit', "$Issue", '--add-label', $InProgressLabel, '--add-assignee', '@me')
            if ($editRes.ExitCode -ne 0) {
                throw "Falha ao fazer claim da issue #$Issue."
            }
        }

        $slug = ConvertTo-BranchSlug -Title $issueObj.title
        $payload = [PSCustomObject]@{
            claimed         = (-not $DryRun)
            number          = [int]$issueObj.number
            title           = $issueObj.title
            suggestedBranch = "feat/issue-$($issueObj.number)-$slug"
            labels          = $labelNames
            url             = $issueObj.url
            body            = $issueObj.body
            comments        = @($issueObj.comments | ForEach-Object { $_.body })
        }

        if ($Json) {
            $payload | ConvertTo-Json -Depth 6
        }
        else {
            Write-Host "Issue #$($payload.number) reivindicada: $($payload.title)" -ForegroundColor Green
            Write-Host "Branch sugerida: $($payload.suggestedBranch)"
            Write-Host "URL: $($payload.url)"
            Write-Host ""
            Write-Host "--- DESCRICAO ---"
            Write-Host $payload.body
        }
    }

    'release' {
        if ($Issue -le 0) {
            throw "Informe -Issue <numero> para liberar uma issue."
        }

        if (-not $DryRun) {
            & gh issue edit $Issue --remove-label $InProgressLabel 2>$null | Out-Null
            if (-not [string]::IsNullOrWhiteSpace($Reason)) {
                & gh issue comment $Issue --body "Execucao liberada pelo agente: $Reason" | Out-Null
            }
        }

        Write-Host "Issue #$Issue liberada (label '$InProgressLabel' removida)." -ForegroundColor Cyan
    }
}
