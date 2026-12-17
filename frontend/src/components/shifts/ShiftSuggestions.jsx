import { useState } from "react";
import { Alert, Badge, Button, Card, Form, Spinner, Table } from "react-bootstrap";
import { keycloak } from "../../keycloak";
import { API_URL } from "../../config";

// yyyy-mm-dd in the browser's time zone (toISOString would use UTC and can be a day off)
function toDateInput(d) {
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function nextMonday(today = new Date()) {
  const d = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  d.setDate(d.getDate() + (((8 - d.getDay()) % 7) || 7));
  return toDateInput(d);
}

// "2026-12-21" -> "Mon Dec 21", read as a local date (new Date("2026-12-21") would be UTC midnight)
function dayLabel(date) {
  return new Date(`${date}T00:00`).toLocaleDateString("en-US", { weekday: "short", month: "short", day: "numeric" });
}

// Manager-only: Claude proposes a week of shifts from everyone's availability, and each one can be
// created with the existing shift endpoint (which still checks availability and overlaps).
export default function ShiftSuggestions({ onShiftCreated }) {
  const [week, setWeek] = useState(nextMonday());
  const [isLoading, setIsLoading] = useState(false);
  const [result, setResult] = useState(null); // { weekStart, shifts, gaps, skipped, message }
  const [error, setError] = useState(null);
  const [rowStatus, setRowStatus] = useState({}); // index -> { state: "creating" | "created" | "error", text }

  const suggest = async () => {
    setIsLoading(true);
    setError(null);
    setResult(null);
    setRowStatus({});
    try {
      const res = await fetch(`${API_URL}/api/ai/shift-suggestions`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${keycloak.token}` },
        body: JSON.stringify({ weekStart: week }),
      });
      if (!res.ok) {
        const text = await res.text();
        throw new Error(text || `Request failed (${res.status})`);
      }
      setResult(await res.json());
    } catch (e) {
      setError(e.message || "Something went wrong");
    } finally {
      setIsLoading(false);
    }
  };

  const createShift = async (shift, index) => {
    setRowStatus((s) => ({ ...s, [index]: { state: "creating" } }));
    try {
      const res = await fetch(`${API_URL}/api/schedule/shift`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${keycloak.token}` },
        body: JSON.stringify({
          userId: shift.userId,
          keycloakId: shift.keycloakId,
          date: shift.date,
          start: shift.start,
          end: shift.end,
        }),
      });
      if (!res.ok) {
        // schedule-service says why, e.g. "Shift overlaps with an existing scheduled shift"
        const text = await res.text();
        setRowStatus((s) => ({ ...s, [index]: { state: "error", text: text || `Error ${res.status}` } }));
        return;
      }
      setRowStatus((s) => ({ ...s, [index]: { state: "created" } }));
      onShiftCreated?.();
    } catch {
      setRowStatus((s) => ({ ...s, [index]: { state: "error", text: "Could not reach the server." } }));
    }
  };

  const createAll = async () => {
    // One at a time, so each is checked against the ones created before it
    for (const [index, shift] of result.shifts.entries()) {
      if (rowStatus[index]?.state !== "created") await createShift(shift, index);
    }
  };

  const allCreated = result?.shifts.length > 0 && result.shifts.every((_, i) => rowStatus[i]?.state === "created");

  return (
    <Card className="mb-4 shadow-sm">
      <Card.Header className="bg-dark text-white">Suggest a schedule with Claude</Card.Header>
      <Card.Body>
        <div className="d-flex align-items-end gap-3 flex-wrap">
          <Form.Group>
            <Form.Label htmlFor="suggest-week">Week of</Form.Label>
            <Form.Control id="suggest-week" type="date" value={week} onChange={(e) => setWeek(e.target.value)} />
          </Form.Group>
          <Button variant="dark" onClick={suggest} disabled={isLoading || !week}>
            {isLoading ? (
              <>
                <Spinner as="span" animation="border" size="sm" className="me-2" />
                Planning the week...
              </>
            ) : (
              "Suggest schedule"
            )}
          </Button>
          <small className="text-muted">
            Claude plans shifts from everyone's availability, around shifts already scheduled. Nothing is created until you click Create.
          </small>
        </div>

        {error && <Alert variant="danger" className="mt-3 mb-0">{error}</Alert>}

        {result && (
          <div className="mt-3">
            {result.message && <Alert variant="secondary">{result.message}</Alert>}
            {/* Worked out by ai-service from the existing shifts and these suggestions, not by Claude */}
            {!result.message &&
              (result.gaps.length > 0 ? (
                <Alert variant="warning">
                  <strong>Still not covered</strong> if you create all of these:{" "}
                  {result.gaps.map((g) => `${dayLabel(g.date)} ${g.start}-${g.end}`).join(", ")}
                </Alert>
              ) : (
                <Alert variant="success">Every coverage hour is covered if you create all of these.</Alert>
              ))}
            {result.shifts.length === 0 ? (
              <p className="text-muted mb-0">No new shifts to suggest for the week of {dayLabel(result.weekStart)}.</p>
            ) : (
              <>
                <Table responsive size="sm" className="align-middle">
                  <thead className="table-light">
                    <tr>
                      <th>Caregiver</th>
                      <th>Day</th>
                      <th>Time</th>
                      <th>Why</th>
                      <th></th>
                    </tr>
                  </thead>
                  <tbody>
                    {result.shifts.map((s, i) => {
                      const status = rowStatus[i];
                      return (
                        <tr key={i}>
                          <td>{s.email}</td>
                          <td className="text-nowrap">{dayLabel(s.date)}</td>
                          <td className="text-nowrap">{s.start} - {s.end}</td>
                          <td>
                            <small>{s.reason}</small>
                            {status?.state === "error" && <div className="text-danger small">{status.text}</div>}
                          </td>
                          <td className="text-end">
                            {status?.state === "created" ? (
                              <Badge bg="success">Created</Badge>
                            ) : (
                              <Button
                                size="sm"
                                variant="outline-success"
                                disabled={status?.state === "creating"}
                                onClick={() => createShift(s, i)}
                              >
                                Create
                              </Button>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </Table>
                <div className="d-flex justify-content-between align-items-center">
                  <small className="text-muted">
                    Suggestions only; check them before creating.
                    {result.skipped > 0 &&
                      ` ${result.skipped} of Claude's shifts broke a scheduling rule and were left out.`}
                  </small>
                  <Button variant="success" size="sm" onClick={createAll} disabled={allCreated}>
                    Create all
                  </Button>
                </div>
              </>
            )}
          </div>
        )}
      </Card.Body>
    </Card>
  );
}
