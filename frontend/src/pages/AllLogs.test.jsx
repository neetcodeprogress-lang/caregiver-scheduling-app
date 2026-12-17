import { render, screen } from "@testing-library/react";
import AllLogs from "./AllLogs";

vi.mock("../keycloak", () => ({ keycloak: { token: "test-token" } }));

beforeEach(() => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => [] }));
});

afterEach(() => {
  vi.unstubAllGlobals();
});

test("caregivers can create a new log", async () => {
  render(<AllLogs localUser={{ title: "CAREGIVER" }} />);
  expect(await screen.findByRole("button", { name: "Create new log" })).toBeInTheDocument();
});

test("managers see the logs but can't create one", async () => {
  render(<AllLogs localUser={{ title: "MANAGER" }} />);
  expect(await screen.findByText("No logs found")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Create new log" })).not.toBeInTheDocument();
});
