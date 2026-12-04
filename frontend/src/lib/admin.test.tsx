import { afterEach, describe, expect, it, vi } from "vitest";
import { renderHook, waitFor } from "@testing-library/react";
import { QueryClientProvider } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { apiClient } from "./api-client";
import { createQueryClient } from "./query-client";
import {
  adminKeys,
  coachInviteUrl,
  useAdminAccounts,
  useAdminCoach,
  useAdminCoachAthletes,
  useAdminCoaches,
  useAdminSummary,
  useChangeCoachStatus,
  useChangeOwnPassword,
  useCreateAdmin,
  useCreateCoach,
  useResendCoachInvite,
  useResetAdminPassword,
  useRevokeCoachInvite,
} from "./admin";
import { useAcceptCoachInvite, useCoachInvitePreview } from "./coach-invites";

function createWrapper() {
  const client = createQueryClient();
  return function Wrapper({ children }: { children: ReactNode }) {
    return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  };
}

describe("admin.ts & coach-invites.ts contracts (T-111)", () => {
  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it("builds hierarchical query keys and invite URL", () => {
    expect(adminKeys.all).toEqual(["admin"]);
    expect(adminKeys.summary()).toEqual(["admin", "summary"]);
    expect(adminKeys.coaches({ status: "ACTIVE" })).toEqual([
      "admin",
      "coaches",
      { status: "ACTIVE" },
    ]);
    expect(adminKeys.coach("coach-1")).toEqual(["admin", "coaches", "coach-1"]);
    expect(adminKeys.coachAthletes("coach-1", "ACTIVE")).toEqual([
      "admin",
      "coaches",
      "coach-1",
      "athletes",
      "ACTIVE",
    ]);
    expect(adminKeys.admins()).toEqual(["admin", "admins"]);
    expect(coachInviteUrl("tok_123")).toMatch(/\/convite-coach\/tok_123$/);
  });

  it("fetches summary, coaches with filters, coach detail, coach athletes and admin accounts", async () => {
    const getSpy = vi.spyOn(apiClient, "get").mockImplementation(async (url) => {
      if (url === "/admin/summary") {
        return {
          data: {
            totalCoaches: 3,
            activeCoaches: 2,
            suspendedCoaches: 1,
            cancelledCoaches: 1,
            pendingInvites: 1,
            activeAthletes: 3,
            adminCount: 2,
          },
        };
      }
      if (url === "/admin/coaches") {
        return { data: { items: [], total: 0 } };
      }
      if (url === "/admin/coaches/c-1") {
        return { data: { coachId: "c-1", name: "Coach", status: "ACTIVE" } };
      }
      if (url === "/admin/coaches/c-1/athletes") {
        return { data: [] };
      }
      if (url === "/admin/admins") {
        return { data: [] };
      }
      throw new Error(`Unexpected GET ${url}`);
    });

    const wrapper = createWrapper();
    const summaryHook = renderHook(() => useAdminSummary(), { wrapper });
    const listHook = renderHook(
      () =>
        useAdminCoaches({
          status: "ACTIVE",
          accessStatus: "INVITE_PENDING",
          search: "maria",
          includeArchived: true,
        }),
      { wrapper }
    );
    const detailHook = renderHook(() => useAdminCoach("c-1"), { wrapper });
    const athletesHook = renderHook(() => useAdminCoachAthletes("c-1", "ACTIVE"), {
      wrapper,
    });
    const adminsHook = renderHook(() => useAdminAccounts(), { wrapper });

    await waitFor(() => {
      expect(summaryHook.result.current.isSuccess).toBe(true);
      expect(listHook.result.current.isSuccess).toBe(true);
      expect(detailHook.result.current.isSuccess).toBe(true);
      expect(athletesHook.result.current.isSuccess).toBe(true);
      expect(adminsHook.result.current.isSuccess).toBe(true);
    });

    expect(getSpy).toHaveBeenCalledWith("/admin/summary");
    expect(getSpy).toHaveBeenCalledWith("/admin/coaches", {
      params: {
        status: "ACTIVE",
        accessStatus: "INVITE_PENDING",
        search: "maria",
        includeArchived: true,
      },
    });
    expect(getSpy).toHaveBeenCalledWith("/admin/coaches/c-1");
    expect(getSpy).toHaveBeenCalledWith("/admin/coaches/c-1/athletes", {
      params: { status: "ACTIVE" },
    });
    expect(getSpy).toHaveBeenCalledWith("/admin/admins");
  });

  it("sends exact mutation payloads for coaches, invites, admins and passwords", async () => {
    const postSpy = vi.spyOn(apiClient, "post").mockResolvedValue({ data: {} });
    const putSpy = vi.spyOn(apiClient, "put").mockResolvedValue({
      data: { accessToken: "new-access", refreshToken: "new-refresh" },
    });
    const deleteSpy = vi.spyOn(apiClient, "delete").mockResolvedValue({ data: null });

    const wrapper = createWrapper();

    const createCoach = renderHook(() => useCreateCoach(), { wrapper });
    await createCoach.result.current.mutateAsync({
      name: "Marina",
      email: "marina@procoach.app",
    });
    expect(postSpy).toHaveBeenCalledWith("/admin/coaches", {
      name: "Marina",
      email: "marina@procoach.app",
    });

    const resend = renderHook(() => useResendCoachInvite(), { wrapper });
    await resend.result.current.mutateAsync("c-1");
    expect(postSpy).toHaveBeenCalledWith("/admin/coaches/c-1/invites/resend");

    const revoke = renderHook(() => useRevokeCoachInvite("c-1"), { wrapper });
    await revoke.result.current.mutateAsync();
    expect(deleteSpy).toHaveBeenCalledWith("/admin/coaches/c-1/invites");

    const changeStatus = renderHook(() => useChangeCoachStatus("c-1"), { wrapper });
    await changeStatus.result.current.mutateAsync({
      status: "SUSPENDED",
      reason: "Pendência contratual",
    });
    expect(postSpy).toHaveBeenCalledWith("/admin/coaches/c-1/status", {
      status: "SUSPENDED",
      reason: "Pendência contratual",
    });

    const createAdmin = renderHook(() => useCreateAdmin(), { wrapper });
    await createAdmin.result.current.mutateAsync({
      username: "ops.admin",
      email: "ops@procoach.local",
      password: "Password123!",
    });
    expect(postSpy).toHaveBeenCalledWith("/admin/admins", {
      username: "ops.admin",
      email: "ops@procoach.local",
      password: "Password123!",
    });

    const changeOwn = renderHook(() => useChangeOwnPassword(), { wrapper });
    await changeOwn.result.current.mutateAsync({
      currentPassword: "procoach",
      newPassword: "NewStrongPassword1!",
    });
    expect(putSpy).toHaveBeenCalledWith("/admin/me/password", {
      currentPassword: "procoach",
      newPassword: "NewStrongPassword1!",
    });
    expect(localStorage.getItem("procoach.token")).toBe("new-access");
    expect(localStorage.getItem("procoach.refreshToken")).toBe("new-refresh");

    const resetOther = renderHook(() => useResetAdminPassword(), { wrapper });
    await resetOther.result.current.mutateAsync({
      userId: "admin-2",
      newPassword: "ResetPassword123!",
    });
    expect(putSpy).toHaveBeenCalledWith("/admin/admins/admin-2/password", {
      newPassword: "ResetPassword123!",
    });
  });

  it("queries and accepts public coach invites and saves session", async () => {
    const getSpy = vi.spyOn(apiClient, "get").mockResolvedValue({
      data: {
        coachName: "Marina",
        email: "marina@procoach.app",
        expiresAt: "2026-12-20T00:00:00Z",
      },
    });
    const postSpy = vi.spyOn(apiClient, "post").mockResolvedValue({
      data: { accessToken: "coach-jwt", refreshToken: "coach-refresh" },
    });

    const wrapper = createWrapper();
    const preview = renderHook(() => useCoachInvitePreview("tok_abc"), { wrapper });
    await waitFor(() => expect(preview.result.current.isSuccess).toBe(true));
    expect(getSpy).toHaveBeenCalledWith("/auth/coach-invites/tok_abc");

    const accept = renderHook(() => useAcceptCoachInvite("tok_abc"), { wrapper });
    await accept.result.current.mutateAsync("SenhaCoach123!");
    expect(postSpy).toHaveBeenCalledWith("/auth/coach-invites/tok_abc/accept", {
      password: "SenhaCoach123!",
    });
    expect(localStorage.getItem("procoach.token")).toBe("coach-jwt");
    expect(localStorage.getItem("procoach.refreshToken")).toBe("coach-refresh");
  });
});
