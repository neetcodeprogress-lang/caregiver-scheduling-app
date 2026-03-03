import { useState, useEffect } from "react";
import { Row, Col, Form, Button, Card, Alert } from "react-bootstrap";
import { keycloak } from "../App";

const DAYS = [
  "SUNDAY",
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
];

export default function Availability({ localUser, token }) {
  const [schedule, setSchedule] = useState({});
  const [loading, setLoading] = useState(true);
  const [message, setMessage] = useState(null);

  //Fetch current availability on mount
  useEffect(() => {
    // Only fetch if keycloak is initialized and the token exists
    if (keycloak && keycloak.token) {
      fetchAvailability();
    } else {
      console.log("Keycloak not ready yet, waiting...");
    }
  }, [keycloak.token]);

  const fetchAvailability = async () => {
    try {
      const response = await fetch(
        "http://localhost:8181/api/schedule/availability/me",
        {
          headers: {
            Authorization: `Bearer ${keycloak.token}`,
            "X-User-Id": localUser.keycloakId,
          },
        },
      );

      if (response.ok) {
        const data = await response.json();

        // Map the array [ {day: "MONDAY", start: "09:00"...} ] to a lookup object
        const mappedSchedule = {};
        data.forEach((item) => {
          mappedSchedule[item.day] = {
            start: item.start ? item.start.substring(0, 5): "", // Format to HH:mm for HTML5 input
            end: item.end ? item.end.substring(0, 5) : "",
          };
        });
        setSchedule(mappedSchedule);
      }
    } catch (error) {
      console.error("Error loading availability", error);
    } finally {
      setLoading(false);
    }
  };

  // Handle input changes
  const handleTimeChange = (day, field, value) => {
    setSchedule((prev) => ({
      ...prev,
      [day]: { ...prev[day], [field]: value },
    }));
  };

  // Save full week (batch save)
  const handleSave = async () => {
    const batchRequests = DAYS.map((day) => ({
      userId: localUser.id, // Integer from your localUser prop
      keycloakId: localUser.keycloakId, // String
      day: day,
      // If the user clears a field, send null so the backend deletes it
      start: schedule[day]?.start ? `${schedule[day].start}` : null,
      end: schedule[day]?.end ? `${schedule[day].end}` : null,
    }));

    try {
      const response = await fetch(
        "http://localhost:8181/api/schedule/availability/batch",
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${keycloak.token}`,
            "X-User-Id": localUser.keycloakId,
          },
          body: JSON.stringify(batchRequests),
        },
      );

      if (response.ok) {
        setMessage({ type: "success", text: "Weekly schedule updated!" });
        fetchAvailability(); // Refresh data
      } else {
        setMessage({ type: "danger", text: "Failed to save schedule." });
      }
    } catch (error) {
      setMessage({ type: "danger", text: "Network error. Try again later." });
    }
  };

  if (loading) return <p>Loading...</p>;

  return (
    // <Container className="mt-4">
    <Card className="shadow">
      <Card.Header className="bg-dark text-white">
        <h5>My Availability</h5>
        <p>User ID: {localUser.id}</p>
      </Card.Header>
      <Card.Body>
        {message && (
          <Alert
            variant={message.type}
            onClose={() => setMessage(null)}
            dismissible
          >
            {message.text}
          </Alert>
        )}

        {DAYS.map((day) => (
          <Row key={day} className="mb-3 align-items-center border-bottom pb-2">
            <Col xs={3}>
              <p>{day}</p>
            </Col>
            <Col xs={4}>
              <Form.Group>
                <Form.Label className="small">Start</Form.Label>
                <Form.Control
                  type="time"
                  value={schedule[day]?.start || ""}
                  onChange={(e) =>
                    handleTimeChange(day, "start", e.target.value)
                  }
                />
              </Form.Group>
            </Col>
            <Col>
              <Form.Group>
                <Form.Label className="small">End</Form.Label>
                <Form.Control
                  type="time"
                  value={schedule[day]?.end || ""}
                  onChange={(e) => handleTimeChange(day, "end", e.target.value)}
                />
              </Form.Group>
            </Col>
            <Col xs={1}>
              <Button
                variant="outline-danger"
                //   className="text-danger p-0"
                onClick={() =>
                  handleTimeChange(day, "start", "") ||
                  handleTimeChange(day, "end", "")
                }
              >
                Clear
              </Button>
            </Col>
          </Row>
        ))}

        <Button variant="outline-success" onClick={handleSave}>
          Save Weekly Availability
        </Button>
      </Card.Body>
    </Card>
    // </Container>
  );
}
