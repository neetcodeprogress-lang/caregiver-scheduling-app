// "2026-12-21" -> that day at midnight in the browser's time zone.
// new Date("2026-12-21") would be midnight UTC, which is still the day before in the US.
export function localDate(yyyyMmDd) {
  return new Date(`${yyyyMmDd}T00:00`);
}
