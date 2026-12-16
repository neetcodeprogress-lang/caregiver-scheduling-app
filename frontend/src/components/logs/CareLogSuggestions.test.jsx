import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import CareLogSuggestions from "./CareLogSuggestions";

// The real keycloak module talks to a Keycloak server; the component only needs a token
vi.mock("../../keycloak", () => ({ keycloak: { token: "test-token" } }));

afterEach(() => {
  vi.unstubAllGlobals();
});

function answerWith(status, body) {
  const fetchMock = vi.fn().mockResolvedValue({
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
    text: async () => body,
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

test("doesn't call the API until the button is clicked", () => {
  const fetchMock = answerWith(200, { suggestions: [], logsUsed: 0, days: 30 });
  render(<CareLogSuggestions />);
  expect(fetchMock).not.toHaveBeenCalled();
});

test("shows Claude's suggestions after clicking the button", async () => {
  const fetchMock = answerWith(200, {
    suggestions: [
      { title: "Offer water with meals", category: "HYDRATION", reason: "Only 2 glasses logged most days." },
      { title: "Try oatmeal again", category: "FOOD", reason: "Breakfast was finished both times." },
    ],
    logsUsed: 12,
    days: 30,
  });
  render(<CareLogSuggestions />);

  await userEvent.click(screen.getByRole("button", { name: "Suggest ideas" }));

  expect(await screen.findByText("Offer water with meals")).toBeInTheDocument();
  expect(screen.getByText("Try oatmeal again")).toBeInTheDocument();
  expect(screen.getByText(/Based on 12 logs from the last 30 days/)).toBeInTheDocument();
  const [url, options] = fetchMock.mock.calls[0];
  expect(url).toMatch(/\/api\/ai\/carelog-suggestions$/);
  expect(options.method).toBe("POST");
  expect(options.headers.Authorization).toBe("Bearer test-token");
});

test("says so when there are no recent logs", async () => {
  answerWith(200, { suggestions: [], logsUsed: 0, days: 30 });
  render(<CareLogSuggestions />);

  await userEvent.click(screen.getByRole("button", { name: "Suggest ideas" }));

  expect(await screen.findByText(/No care logs in the last 30 days/)).toBeInTheDocument();
});

test("shows the server's message when the request fails", async () => {
  answerWith(503, "Claude is unavailable right now. Try again in a minute.");
  render(<CareLogSuggestions />);

  await userEvent.click(screen.getByRole("button", { name: "Suggest ideas" }));

  expect(await screen.findByText("Claude is unavailable right now. Try again in a minute.")).toBeInTheDocument();
});
