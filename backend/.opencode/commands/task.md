---
description: Implementa uma task do TASKS.md (uso - /task T-018)
---

Implemente a task **$ARGUMENTS** seguindo o processo de "Backlog e como trabalhar tasks" do AGENTS.md.

Economia de contexto (importante):
- Localize SÓ a linha da task em TASKS.md (grep pelo ID). Não leia o arquivo inteiro.
- Consulte `docs/US_MAP.md` para saber quais US reais (US-0XX) valem para a task e leia SÓ essas seções em USER_STORIES.md.
- Do UML, leia só a seção do agregado que você vai tocar.
- Antes de sair fazendo greps no backend, consulte o grafo na raiz do repo (`graphify explain`, `graphify callers`, `graphify path`, `graphify tests`) para mapear dependências e impacto.

Passos:
1. Confira a coluna "Depende de". Se alguma dependência estiver `[ ]`, PARE e me avise.
2. Releia as regras inegociáveis do AGENTS.md (inclusive: `coachId` vem sempre do JWT, nunca do body/params).
3. Atualize a `main` (`git checkout main && git pull`) e crie a branch da task a partir dela (`feat/<task-id-minusculo>-<slug-curto>`).
4. Se a linha da task referenciar uma issue do GitHub (`GitHub #NNN`), busque-a (`gh issue view NNN`) e use o escopo/critérios dela para confirmar a implementação. Não invente número de issue.
5. Implemente em camadas (domain -> application -> infrastructure -> interfaces), só o que a task pede.
6. Escreva testes cobrindo os critérios de aceite das US, priorizando versionamento/auditoria.
7. Rode o gate (`/gate`) e corrija falhas, incluindo boundaries do Spring Modulith. Máximo 3 tentativas; se não passar, pare e explique.
8. Se alterou código do backend, rode `graphify update .` na raiz do repo para atualizar `graphify-out/`.
9. Marque `[x]` apenas na linha desta task em TASKS.md.
10. Faça commit e push da branch (`git push -u origin <branch>`).
11. Abra a PR com `gh pr create` e inclua no corpo `Closes #NNN` (número da issue da task), para que ela feche automaticamente no merge. Se a PR já existir, garanta que o corpo contenha `Closes #NNN`. Se `gh` falhar, deixe a branch/commit enviados e informe o link de criação da PR.
12. Resuma em poucas linhas o que mudou, o que ficou de fora e o link da PR.

Observação: fechar a PR sem merge **não** fecha a issue; ela só fecha quando a PR com `Closes #NNN` for mergeada na branch padrão. Se a task não tiver issue no GitHub, pule a referência `Closes` e avise.

Escopo: faça somente esta task. Não refatore código não relacionado e não mexa em outras tasks.
Se a task conflitar com uma regra inegociável, pare e pergunte.
Se a task não existir em TASKS.md, avise em vez de inventar.
