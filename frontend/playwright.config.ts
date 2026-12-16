import { defineConfig } from "@playwright/test";

const mavenWrapper = process.platform === "win32" ? "mvnw.cmd" : "./mvnw";

export default defineConfig({
  testDir: ".",
  // Só specs E2E: sem isso o Playwright também coleta os *.test.tsx do Vitest
  // (testMatch padrão) e `npm run test:e2e` falha antes de rodar qualquer teste.
  testMatch: /.*\.spec\.ts$/,
  fullyParallel: false,
  // Os specs criam coach/atleta via API no mesmo backend; rodar em série evita
  // flakiness de estado compartilhado (ex.: 401 intermitente no registro).
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: "http://127.0.0.1:5173",
    browserName: "chromium",
    headless: true,
    screenshot: "only-on-failure",
    trace: "retain-on-failure",
  },
  webServer: [
    {
      command: `${mavenWrapper} spring-boot:run -Dspring-boot.run.profiles=h2 -Dspring-boot.run.useTestClasspath=true`,
      cwd: "../backend",
      url: "http://127.0.0.1:8080/actuator/health",
      reuseExistingServer: !process.env.CI,
      timeout: 180_000,
      env: {
        SPRING_PROFILES_ACTIVE: "h2",
        SPRING_DATASOURCE_URL:
          "jdbc:h2:mem:procoach-e2e;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=YEAR",
        SPRING_DATASOURCE_USERNAME: "sa",
        SPRING_DATASOURCE_PASSWORD: "",
        SPRING_DATASOURCE_DRIVER_CLASS_NAME: "org.h2.Driver",
        SPRING_FLYWAY_ENABLED: "false",
        SPRING_JPA_HIBERNATE_DDL_AUTO: "create-drop",
        PROCOACH_JWT_SECRET: "procoach-e2e-test-jwt-secret-0123456789",
        PROCOACH_MFA_ENABLED: "false",
        PROCOACH_NOTIFICATION_ASYNC: "false",
        PROCOACH_NOTIFICATION_RETRY_ENABLED: "false",
        PROCOACH_EMAIL_ENABLED: "false",
        PROCOACH_PUSH_PROVIDER: "log",
      },
    },
    {
      command: "npm run dev -- --host 127.0.0.1",
      url: "http://127.0.0.1:5173",
      reuseExistingServer: !process.env.CI,
      timeout: 60_000,
    },
  ],
});
