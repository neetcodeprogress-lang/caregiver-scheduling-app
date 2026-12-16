import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import CareLogQuestion from "./CareLogQuestion";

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

test("Ask is disabled until a question is typed", async () => {
  const fetchMock = answerWith(200, { answer: "x", logsUsed: 1, days: 30 });
  render(<CareLogQuestion />);

  expect(screen.getByRole("button", { name: "Ask" })).toBeDisabled();
  await userEvent.type(screen.getByLabelText("Ask Claude about the care logs"), "   ");
  expect(screen.getByRole("button", { name: "Ask" })).toBeDisabled();
  expect(fetchMock).not.toHaveBeenCalled();
});

test("sends the question and shows Claude's answer", async () => {
  const fetchMock = answerWith(200, { answer: "She sleeps better after walks.", logsUsed: 24, days: 30 });
  render(<CareLogQuestion />);

  await userEvent.type(screen.getByLabelText("Ask Claude about the care logs"), "How is she sleeping?");
  await userEvent.click(screen.getByRole("button", { name: "Ask" }));

  expect(await screen.findByText("She sleeps better after walks.")).toBeInTheDocument();
  expect(screen.getByText(/Based on 24 logs from the last 30 days/)).toBeInTheDocument();
  const [url, options] = fetchMock.mock.calls[0];
  expect(url).toMatch(/\/api\/ai\/carelog-question$/);
  expect(options.method).toBe("POST");
  expect(options.headers.Authorization).toBe("Bearer test-token");
  expect(JSON.parse(options.body)).toEqual({ question: "How is she sleeping?" });
});

test("pressing Enter asks too", async () => {
  const fetchMock = answerWith(200, { answer: "Yes, oatmeal.", logsUsed: 3, days: 30 });
  render(<CareLogQuestion />);

  await userEvent.type(screen.getByLabelText("Ask Claude about the care logs"), "Did she eat breakfast?{enter}");

  expect(await screen.findByText("Yes, oatmeal.")).toBeInTheDocument();
  expect(fetchMock).toHaveBeenCalledTimes(1);
});

test("says so when there are no recent logs", async () => {
  answerWith(200, { answer: null, logsUsed: 0, days: 30 });
  render(<CareLogQuestion />);

  await userEvent.type(screen.getByLabelText("Ask Claude about the care logs"), "How is she?{enter}");

  expect(await screen.findByText(/No care logs in the last 30 days/)).toBeInTheDocument();
});

test("shows the server's message when the request fails", async () => {
  answerWith(503, "Claude is unavailable right now. Try again in a minute.");
  render(<CareLogQuestion />);

  await userEvent.type(screen.getByLabelText("Ask Claude about the care logs"), "How is she?{enter}");

  expect(await screen.findByText("Claude is unavailable right now. Try again in a minute.")).toBeInTheDocument();
});
