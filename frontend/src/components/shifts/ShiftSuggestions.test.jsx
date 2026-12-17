import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import ShiftSuggestions, { nextMonday } from "./ShiftSuggestions";

// The real keycloak module talks to a Keycloak server; the component only needs a token
vi.mock("../../keycloak", () => ({ keycloak: { token: "test-token" } }));

afterEach(() => {
  vi.unstubAllGlobals();
});

function response(status, body) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
    text: async () => body,
  };
}

const PLAN = {
  weekStart: "2026-12-21",
  shifts: [
    { userId: 2, keycloakId: "kc-2", email: "caregiver1@example.com", date: "2026-12-21", start: "13:00", end: "17:00", reason: "Covers Monday afternoon." },
    { userId: 4, keycloakId: "kc-4", email: "caregiver2@example.com", date: "2026-12-22", start: "14:00", end: "20:00", reason: "Covers Tuesday evening." },
  ],
  gaps: [{ date: "2026-12-21", start: "08:00", end: "09:00" }],
  skipped: 1,
  message: null,
};

// Answers by URL: the suggestions call, then shift creation
function stubFetch({ suggestions = response(200, PLAN), createShift = response(201, "Shift created") } = {}) {
  const fetchMock = vi.fn((url) =>
    Promise.resolve(url.endsWith("/api/ai/shift-suggestions") ? suggestions : createShift),
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

test("nextMonday is the Monday after today", () => {
  expect(nextMonday(new Date(2026, 11, 16))).toBe("2026-12-21"); // Wednesday
  expect(nextMonday(new Date(2026, 11, 21))).toBe("2026-12-28"); // a Monday: the next one
  expect(nextMonday(new Date(2026, 11, 20))).toBe("2026-12-21"); // Sunday
});

test("asks for the chosen week only when the button is clicked, and shows the plan", async () => {
  const fetchMock = stubFetch();
  render(<ShiftSuggestions />);
  expect(fetchMock).not.toHaveBeenCalled();

  const week = screen.getByLabelText("Week of");
  await userEvent.clear(week);
  await userEvent.type(week, "2026-12-21");
  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));

  expect(await screen.findByText("Covers Monday afternoon.")).toBeInTheDocument();
  expect(screen.getByText("caregiver2@example.com")).toBeInTheDocument();
  expect(screen.getByText("Mon, Dec 21")).toBeInTheDocument();
  expect(screen.getByText(/Still not covered/).closest(".alert")).toHaveTextContent("Mon, Dec 21 08:00-09:00");
  expect(screen.getByText(/1 of Claude's shifts broke a scheduling rule/)).toBeInTheDocument();
  const [url, options] = fetchMock.mock.calls[0];
  expect(url).toMatch(/\/api\/ai\/shift-suggestions$/);
  expect(options.method).toBe("POST");
  expect(options.headers.Authorization).toBe("Bearer test-token");
  expect(JSON.parse(options.body)).toEqual({ weekStart: "2026-12-21" });
});

test("Create sends the shift to the schedule service and refreshes the list", async () => {
  const fetchMock = stubFetch();
  const onShiftCreated = vi.fn();
  render(<ShiftSuggestions onShiftCreated={onShiftCreated} />);
  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));
  const row = (await screen.findByText("Covers Monday afternoon.")).closest("tr");

  await userEvent.click(within(row).getByRole("button", { name: "Create" }));

  expect(await within(row).findByText("Created")).toBeInTheDocument();
  expect(onShiftCreated).toHaveBeenCalledTimes(1);
  const [url, options] = fetchMock.mock.calls[1];
  expect(url).toMatch(/\/api\/schedule\/shift$/);
  expect(options.method).toBe("POST");
  expect(JSON.parse(options.body)).toEqual({ userId: 2, keycloakId: "kc-2", date: "2026-12-21", start: "13:00", end: "17:00" });
});

test("a shift the schedule service rejects shows its reason in that row", async () => {
  stubFetch({ createShift: response(409, "Shift overlaps with an existing scheduled shift") });
  render(<ShiftSuggestions />);
  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));
  const row = (await screen.findByText("Covers Monday afternoon.")).closest("tr");

  await userEvent.click(within(row).getByRole("button", { name: "Create" }));

  expect(await within(row).findByText("Shift overlaps with an existing scheduled shift")).toBeInTheDocument();
  expect(within(row).getByRole("button", { name: "Create" })).toBeInTheDocument();
});

test("Create all creates every shift", async () => {
  const fetchMock = stubFetch();
  render(<ShiftSuggestions />);
  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));
  await screen.findByText("Covers Monday afternoon.");

  await userEvent.click(screen.getByRole("button", { name: "Create all" }));

  expect(await screen.findAllByText("Created")).toHaveLength(2);
  expect(fetchMock).toHaveBeenCalledTimes(3);
  expect(screen.getByRole("button", { name: "Create all" })).toBeDisabled();
});

test("says so when every coverage hour is covered", async () => {
  stubFetch({ suggestions: response(200, { ...PLAN, gaps: [], skipped: 0 }) });
  render(<ShiftSuggestions />);

  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));

  expect(await screen.findByText("Every coverage hour is covered if you create all of these.")).toBeInTheDocument();
  expect(screen.queryByText(/broke a scheduling rule/)).not.toBeInTheDocument();
});

test("shows the message when there was nothing to plan with", async () => {
  const message = "No caregiver has set their availability yet, so there's nothing to schedule.";
  stubFetch({ suggestions: response(200, { weekStart: "2026-12-21", shifts: [], gaps: [], skipped: 0, message }) });
  render(<ShiftSuggestions />);

  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));

  expect(await screen.findByText(message)).toBeInTheDocument();
  expect(screen.getByText(/No new shifts to suggest/)).toBeInTheDocument();
});

test("shows the server's message when suggestions fail", async () => {
  stubFetch({ suggestions: response(403, "Only managers can get schedule suggestions.") });
  render(<ShiftSuggestions />);

  await userEvent.click(screen.getByRole("button", { name: "Suggest schedule" }));

  expect(await screen.findByText("Only managers can get schedule suggestions.")).toBeInTheDocument();
});
