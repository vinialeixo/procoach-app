import { expect, test } from "@playwright/test";

/**
 * Fluxo E2E completo do Painel Admin (T-111 / US-043, GitHub #224):
 *
 * 1. Verifica que o cadastro público de coach (/registro e POST /api/v1/auth/register)
 *    não existe mais (convite-only).
 * 2. Admin default (`admin` / `procoach`) faz login e é forçado a trocar a senha
 *    (com bloqueio de reutilização da senha padrão `procoach`).
 * 3. Admin cria um novo coach por convite e copia o link de uso único.
 * 4. Em um contexto isolado/anônimo, o coach aceita o convite, define a própria senha,
 *    cai em `/coach`, confirma bloqueio em `/admin` e cadastra um atleta.
 * 5. O admin abre o detalhe do coach, vê o atleta (visão operacional, sem conteúdo clínico)
 *    e confirma bloqueio 409 ao tentar arquivar com atleta ativo.
 * 6. O admin cria um segundo administrador em `/admin/admins`.
 *
 * Execução local (sobe backend H2 limpo + Vite automaticamente via `playwright.config.ts`):
 *   cd frontend && npx playwright test admin-panel.spec.ts
 */

const backendUrl = "http://127.0.0.1:8080";
const apiUrl = `${backendUrl}/api/v1`;

test("fluxo completo US-043: admin default -> troca de senha -> convite de coach -> atleta -> segundo admin", async ({
  browser,
  page,
  request,
}) => {
  const suffix = `${Date.now()}-${Math.floor(Math.random() * 100_000)}`;
  const coachName = `Coach E2E ${suffix}`;
  const coachEmail = `coach-e2e-${suffix}@test.com`;
  const athleteName = `Atleta E2E ${suffix}`;
  const secondAdminUsername = `admin.e2e.${suffix}`;
  const secondAdminEmail = `admin-e2e-${suffix}@procoach.local`;

  // 1) Convite-only: /registro redireciona para /login com aviso e endpoint público não aceita cadastro.
  // Sem permitAll no SecurityConfig, uma chamada não autenticada recebe 401 (ou 404 se autenticada).
  const publicRegister = await request.post(`${apiUrl}/auth/register`, {
    data: { name: "Tentativa Pública", email: `pub-${suffix}@test.com`, password: "Password123!" },
  });
  expect([401, 404]).toContain(publicRegister.status());

  await page.goto("/registro");
  await expect(page).toHaveURL(/\/login\?reason=invite-only/);
  await expect(page.getByText("Cadastro por convite")).toBeVisible();
  await expect(page.getByText("Criar conta")).toHaveCount(0);

  // 2) Login do admin default (`admin` / `procoach`) -> troca obrigatória de senha.
  await page.getByLabel("E-mail ou usuário", { exact: true }).fill("admin");
  await page.getByLabel("Senha", { exact: true }).fill("procoach");
  await page.getByRole("button", { name: "Entrar" }).click();

  await expect(page).toHaveURL(/\/admin\/alterar-senha/);
  await expect(page.getByRole("heading", { name: "Defina sua nova senha" })).toBeVisible();

  // Reutilizar "procoach" é rejeitado (BR-ADM-12).
  await page.getByLabel("Senha atual", { exact: true }).fill("procoach");
  await page.getByLabel("Nova senha", { exact: true }).fill("procoach");
  await page.getByLabel("Confirmar nova senha", { exact: true }).fill("procoach");
  await page.getByRole("button", { name: "Salvar senha e entrar no painel" }).click();
  await expect(
    page.getByText("Não é permitido reutilizar a senha padrão.")
  ).toBeVisible();

  // Define senha forte e libera o painel administrativo.
  await page.getByLabel("Nova senha", { exact: true }).fill("AdminForte2026!");
  await page.getByLabel("Confirmar nova senha", { exact: true }).fill("AdminForte2026!");
  await page.getByRole("button", { name: "Salvar senha e entrar no painel" }).click();

  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.getByText("Coaches ativos", { exact: true })).toBeVisible();

  // 3) Admin cria novo coach por convite e captura o link de uso único.
  await page.getByRole("link", { name: "Coaches", exact: true }).click();
  await expect(page).toHaveURL(/\/admin\/coaches/);

  await page.locator("header").getByRole("button", { name: "Novo coach" }).click();
  const coachDialog = page.getByRole("dialog");
  await coachDialog.getByLabel("Nome do coach", { exact: true }).fill(coachName);
  await coachDialog.getByLabel("E-mail", { exact: true }).fill(coachEmail);
  await coachDialog.getByRole("button", { name: "Criar e gerar convite" }).click();

  await expect(coachDialog.getByText("Copie este link agora")).toBeVisible();
  const inviteInput = coachDialog.getByLabel("Link de ativação do coach");
  const inviteUrl = await inviteInput.inputValue();
  expect(inviteUrl).toContain("/convite-coach/");

  await coachDialog.getByRole("button", { name: "Fechar" }).click();
  await expect(page.getByText(coachName)).toBeVisible();

  // 4) Contexto anônimo aceita o convite do coach, entra em /coach e cadastra um atleta.
  const coachContext = await browser.newContext();
  const coachPage = await coachContext.newPage();

  try {
    await coachPage.goto(inviteUrl);
    await expect(coachPage.getByRole("heading", { name: `Olá, ${coachName}` })).toBeVisible();
    await expect(
      coachPage.getByLabel("E-mail do convite", { exact: true })
    ).toHaveValue(coachEmail);

    await coachPage.getByLabel("Senha", { exact: true }).fill("CoachForte2026!");
    await coachPage.getByLabel("Repita a senha", { exact: true }).fill("CoachForte2026!");
    await coachPage.getByRole("button", { name: "Criar meu acesso de coach" }).click();

    await expect(coachPage).toHaveURL(/\/coach/);

    // RBAC: coach não acessa /admin nem a API administrativa.
    const coachToken = await coachPage.evaluate(() =>
      window.localStorage.getItem("procoach.token")
    );
    expect(coachToken).toBeTruthy();

    const forbiddenAdmin = await request.get(`${apiUrl}/admin/coaches`, {
      headers: { Authorization: `Bearer ${coachToken}` },
    });
    expect(forbiddenAdmin.status()).toBe(403);

    await coachPage.goto("/admin");
    await expect(coachPage).toHaveURL(/\/coach/);

    // Convite é de uso único: reabrir o link exibe "Convite inválido".
    await coachPage.goto(inviteUrl);
    await expect(coachPage.getByRole("heading", { name: "Convite inválido" })).toBeVisible();

    // Coach cadastra um atleta na própria carteira.
    await coachPage.goto("/coach/athletes/new");
    await coachPage.getByLabel("Nome", { exact: true }).fill(athleteName);
    await coachPage.getByLabel("Sexo", { exact: true }).selectOption("MALE");
    await coachPage.getByLabel("Data de nascimento", { exact: true }).fill("1995-05-10");
    await coachPage.getByLabel("Altura (cm)", { exact: true }).fill("180");
    await coachPage.getByLabel("Peso (kg)", { exact: true }).fill("82");
    await coachPage.getByLabel("Objetivo", { exact: true }).selectOption("HYPERTROPHY");
    const athleteCreated = coachPage.waitForResponse(
      (res) =>
        new URL(res.url()).pathname === "/api/v1/athletes" &&
        res.request().method() === "POST"
    );
    await coachPage.getByRole("button", { name: "Cadastrar atleta" }).click();
    expect((await athleteCreated).status()).toBe(201);
  } finally {
    await coachContext.close();
  }

  // 5) Admin recarrega coaches, abre o detalhe do coach e vê o atleta (sem conteúdo clínico).
  await page.reload();
  await page.getByLabel("Buscar coach por nome ou e-mail").fill(coachEmail);
  await expect(page.getByText(coachName)).toBeVisible();
  await page.getByRole("link", { name: "Abrir ficha" }).first().click();

  await expect(page.getByRole("heading", { name: coachName })).toBeVisible();
  await expect(page.getByText(athleteName)).toBeVisible();
  await expect(page.getByText("Hipertrofia")).toBeVisible();
  await expect(
    page.getByRole("link", { name: /dieta|treino|avaliação/i })
  ).toHaveCount(0);

  // Arquivamento com atleta ativo é bloqueado com 409 acionável (BR-ADM-06).
  await page.getByRole("button", { name: "Arquivar" }).click();
  const archiveDialog = page.getByRole("dialog");
  await archiveDialog.getByLabel("Motivo", { exact: true }).fill(
    "Tentativa de encerramento com atleta ativo"
  );
  await archiveDialog.getByRole("button", { name: "Arquivar coach" }).click();
  await expect(
    archiveDialog.getByText(/há 1 atleta\(s\) ativo\(s\) na carteira/i)
  ).toBeVisible();
  await archiveDialog.getByRole("button", { name: "Cancelar" }).click();

  // 6) Admin cria um segundo administrador em /admin/admins.
  await page.getByRole("link", { name: "Administradores", exact: true }).click();
  await expect(page).toHaveURL(/\/admin\/admins/);
  await expect(page.getByText("admin (você)")).toBeVisible();

  await page.getByRole("button", { name: "Novo admin" }).click();
  const adminDialog = page.getByRole("dialog");
  await adminDialog.getByLabel("Usuário", { exact: true }).fill(secondAdminUsername);
  await adminDialog.getByLabel("E-mail", { exact: true }).fill(secondAdminEmail);
  await adminDialog.getByLabel("Senha inicial", { exact: true }).fill("SegundoAdmin2026!");
  await adminDialog.getByLabel("Confirmar senha inicial", { exact: true }).fill("SegundoAdmin2026!");
  await adminDialog.getByRole("button", { name: "Criar administrador" }).click();

  await expect(adminDialog.getByText("Conta administrativa criada")).toBeVisible();
  await adminDialog.getByRole("button", { name: "Fechar" }).click();
  await expect(page.getByText(secondAdminUsername)).toBeVisible();
});
