import { localDate } from "./dates";

// vite.config.js runs the tests in Central time, where the UTC-midnight bug shows up
test("reads a yyyy-mm-dd date as that day in the browser's time zone", () => {
  const d = localDate("2026-12-21"); // a Monday
  expect(d.getFullYear()).toBe(2026);
  expect(d.getMonth()).toBe(11);
  expect(d.getDate()).toBe(21);
  expect(d.toLocaleDateString("en-US", { weekday: "long" })).toBe("Monday");
});
