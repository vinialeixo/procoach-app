import { expect, test, type Page } from "@playwright/test";

function encodeFakeJwt(payload: Record<string, unknown>): string {
  const b64 = (obj: Record<string, unknown>) =>
    Buffer.from(JSON.stringify(obj)).toString("base64url");
  return `${b64({ alg: "HS256", typ: "JWT" })}.${b64(payload)}.sig`;
}

async function seedCoachSession(page: Page, userId: string) {
  const token = encodeFakeJwt({
    sub: userId,
    role: "COACH",
    exp: Math.floor(Date.now() / 1000) + 3600,
  });
  await page.route("**/api/v1/athletes**", (route) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify([
        {
          id: "22222222-2222-4222-8222-222222222201",
          name: "Atleta Tour",
          email: "atleta@tour.local",
          sex: "MALE",
          birthDate: "1995-04-12",
          heightCm: 178,
          weightKg: 80,
          goal: "HYPERTROPHY",
          status: "ACTIVE",
          hasCredential: false,
          pendingInvite: null,
        },
      ]),
    })
  );
  await page.addInitScript((jwt: string) => {
    localStorage.setItem("procoach.token", jwt);
  }, token);
}

test.describe("Product Tour (#341)", () => {
  test("primeiro acesso exibe boas-vindas, Agora não persiste e Rever tour reabre", async ({
    page,
  }) => {
    await seedCoachSession(page, `tour-e2e-${Date.now()}`);
    await page.goto("/coach");

    const welcome = page.getByRole("dialog", { name: /Bem-vindo ao ProCoach/i });
    await expect(welcome).toBeVisible();

    await page.getByRole("button", { name: "Agora não" }).click();
    await expect(welcome).toBeHidden();

    // Após reload, não reaparece automaticamente
    await page.reload();
    await page.waitForTimeout(700);
    await expect(page.getByRole("dialog")).toHaveCount(0);

    // "Rever tour" reabre o tour e Esc fecha
    const replay = page.getByRole("button", { name: "Rever tour" });
    await replay.click();
    await expect(page.getByRole("dialog", { name: "Pulso da carteira" })).toBeVisible();

    await page.keyboard.press("Escape");
    await expect(page.getByRole("dialog")).toHaveCount(0);
  });

  test("mobile 390×844 mantém o cartão dentro da viewport sem corte", async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await seedCoachSession(page, `tour-mobile-${Date.now()}`);
    await page.goto("/coach");

    const welcome = page.getByRole("dialog", { name: /Bem-vindo ao ProCoach/i });
    await expect(welcome).toBeVisible();
    const box = await welcome.boundingBox();
    expect(box).not.toBeNull();
    expect(box!.x).toBeGreaterThanOrEqual(0);
    expect(box!.x + box!.width).toBeLessThanOrEqual(390);
    expect(box!.y + box!.height).toBeLessThanOrEqual(844);

    await page.getByRole("button", { name: "Começar tour" }).click();
    const step = page.getByRole("dialog", { name: "Pulso da carteira" });
    await expect(step).toBeVisible();
    const stepBox = await step.boundingBox();
    expect(stepBox).not.toBeNull();
    expect(stepBox!.x).toBeGreaterThanOrEqual(0);
    expect(stepBox!.x + stepBox!.width).toBeLessThanOrEqual(390);
    expect(stepBox!.y + stepBox!.height).toBeLessThanOrEqual(844);
  });
});
