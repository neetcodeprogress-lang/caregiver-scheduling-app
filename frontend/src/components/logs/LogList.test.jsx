import { render, screen } from "@testing-library/react";
import LogList from "./LogList";

test("shows a message when there are no logs", () => {
  render(<LogList logs={[]} />);
  expect(screen.getByText("No logs found")).toBeInTheDocument();
});

test("renders one row per log", () => {
  const logs = [
    { id: "1", category: "MEDICATION", description: "Gave meds" },
    { id: "2", category: "MEAL", description: "Lunch" },
  ];
  render(<LogList logs={logs} />);
  expect(screen.getByText("Gave meds")).toBeInTheDocument();
  expect(screen.getByText("Lunch")).toBeInTheDocument();
  // header row + 2 log rows
  expect(screen.getAllByRole("row")).toHaveLength(3);
});
