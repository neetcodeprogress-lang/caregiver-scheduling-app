import { useState, useEffect } from "react";
import {
  Container,
  Row,
  Col,
  Form,
  Button,
  Card,
  Table,
  Alert,
  Badge,
} from "react-bootstrap";
import { keycloak } from "../keycloak";
import { API_URL } from "../config";
import ShiftSuggestions from "../components/shifts/ShiftSuggestions";
import { localDate } from "../dates";

export default function Shift({ localUser }) {
  const isManager = localUser.title === "MANAGER";

  const [caregivers, setCaregivers] = useState([]);
  const [selectedCaregiver, setSelectedCaregiver] = useState(null);
  const [availability, setAvailability] = useState([]);
  const [shifts, setShifts] = useState([]);
  const [newShift, setNewShift] = useState({ date: "", start: "", end: "" });
  const [message, setMessage] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const init = async () => {
      setLoading(true);
      if (isManager) {
        await fetchAllCaregivers();
        await fetchAllShifts();
      } else {
        await fetchMyShifts();
      }
      setLoading(false);
    };

    init();
  }, [isManager]);

  // --- API CALLS ---

  const fetchAllCaregivers = async () => {
    try {
      const res = await fetch(`${API_URL}/api/user`, {
        headers: {
          Authorization: `Bearer ${keycloak.token}`,
        },
      });
      if (res.ok) {
        const allUsers = await res.json();

        // Filter to include users where title is "CAREGIVER"
        const onlyCaregivers = allUsers.filter(
          (user) => user.title === "CAREGIVER",
        );
        setCaregivers(onlyCaregivers);
      }
    } catch (e) {
      console.error("Error fetching users", e);
    }
  };

  const fetchAllShifts = async () => {
    try {
      const res = await fetch(`${API_URL}/api/schedule/shift`, {
        headers: { Authorization: `Bearer ${keycloak.token}` },
      });
      if (res.ok) setShifts(await res.json());
    } catch (e) {
      console.error("Error fetching all shifts", e);
    }
  };

  const fetchMyShifts = async () => {
    try {
      const res = await fetch(`${API_URL}/api/schedule/shift/me`, {
        headers: {
          Authorization: `Bearer ${keycloak.token}`,
        },
      });
      if (res.ok) setShifts(await res.json());
    } catch (e) {
      console.error("Error fetching my shifts", e);
    }
  };

  const handleCaregiverSelect = async (userId) => {
    if (!userId) {
      setSelectedCaregiver(null);
      setAvailability([]);
      return;
    }
    const user = caregivers.find((c) => c.id === parseInt(userId));
    setSelectedCaregiver(user);
    setAvailability([]); // don't show the previous caregiver's hours while loading

    try {
      // availability is stored by Keycloak id (set by the server), not by user id
      const res = await fetch(
        `${API_URL}/api/schedule/availability/${user.keycloakId}`,
        {
          headers: {
            Authorization: `Bearer ${keycloak.token}`,
          },
        },
      );
      // 404 means this caregiver hasn't saved any availability yet
      if (res.ok) setAvailability(await res.json());
    } catch (e) {
      console.error("Error fetching availability", e);
    }
  };

  const handleCreateShift = async () => {
    setMessage(null);
    try {
      const res = await fetch(`${API_URL}/api/schedule/shift`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${keycloak.token}`,
        },
        body: JSON.stringify({
          userId: selectedCaregiver.id,
          keycloakId: selectedCaregiver.keycloakId,
          ...newShift,
        }),
      });

      if (res.ok) {
        setMessage({
          type: "success",
          text: `Shift Assigned to ${selectedCaregiver.email}!`,
        });
        setNewShift({ date: "", start: "", end: "" }); // Reset form
        fetchAllShifts();
      } else {
        // the schedule service sends the reason as plain text (e.g. "Shift overlaps with an existing scheduled shift")
        const reason = await res.text();
        setMessage({
          type: "danger",
          text: reason || `Could not create the shift (error ${res.status}).`,
        });
      }
    } catch (e) {
      console.error("Error creating shift", e);
      setMessage({
        type: "danger",
        text: "Could not reach the server. Try again.",
      });
    }
  };

  const handleDeleteShift = async (shiftId) => {
    if (!window.confirm("Are you sure you want to delete this shift?")) return;
    try {
      const res = await fetch(
        `${API_URL}/api/schedule/shift/${shiftId}`,
        {
          method: "DELETE",
          headers: { Authorization: `Bearer ${keycloak.token}` },
        },
      );
      if (res.ok) {
        isManager ? fetchAllShifts() : fetchMyShifts();
      }
    } catch (e) {
      console.error("Error deleting shift", e);
    }
  };

  if (loading)
    return (
        <p>Loading Schedule...</p>
    );

  return (
    <Container className="mt-4">
      
      {/* If is manager, show Shift Administration header, otherwise My Work Schedule */}
      <h3>
        {isManager ? "Shift Administration" : "My Work Schedule"}
      </h3>

      {message && (
        <Alert
          variant={message.type}
          dismissible
          onClose={() => setMessage(null)}
        >
          {message.text}
        </Alert>
      )}

      {isManager ? (
        <>
        <ShiftSuggestions onShiftCreated={fetchAllShifts} />
        <Row>
          {/* LEFT SIDE: Selection & Reference */}
          <Col lg={4}>
            <Card className="mb-4 shadow-sm">
              <Card.Body>
                <Form.Label className="fw-bold">
                  Step 1: Select Caregiver
                </Form.Label>
                <Form.Select
                  onChange={(e) => handleCaregiverSelect(e.target.value)}
                >
                  <option value="">Choose a caregiver...</option>
                  {caregivers.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.email}
                    </option>
                  ))}
                </Form.Select>
              </Card.Body>
            </Card>

            {selectedCaregiver && (
              <Card border="info" className="shadow-sm">
                <Card.Header className="bg-info text-white">
                  {selectedCaregiver.email}'s Availability
                </Card.Header>
                <Table size="sm" className="mb-0">
                  <thead>
                    <tr>
                      <th>Day</th>
                      <th>Allowed Hours</th>
                    </tr>
                  </thead>
                  <tbody>
                    {availability.length > 0 ? (
                      availability.map((a) => (
                        <tr key={a.day}>
                          <td>
                            <small>{a.day}</small>
                          </td>
                          <td>
                            <Badge bg="light" text="dark">
                              {a.start.substring(0, 5)} -{" "}
                              {a.end.substring(0, 5)}
                            </Badge>
                          </td>
                        </tr>
                      ))
                    ) : (
                      <tr>
                        <td colSpan="2" className="text-center text-muted">
                          No availability set.
                        </td>
                      </tr>
                    )}
                  </tbody>
                </Table>
              </Card>
            )}
          </Col>

          {/* RIGHT SIDE: Assigning & Current List */}
          <Col lg={8}>
            <Card className="mb-4 shadow-sm">
              <Card.Header className="bg-dark text-white">
                Step 2: Assign Shift
              </Card.Header>
              <Card.Body>
                <Row>
                  <Col md={4}>
                    <Form.Group className="mb-3">
                      <Form.Label>Date</Form.Label>
                      <Form.Control
                        type="date"
                        value={newShift.date}
                        onChange={(e) =>
                          setNewShift({ ...newShift, date: e.target.value })
                        }
                      />
                    </Form.Group>
                  </Col>
                  <Col md={4}>
                    <Form.Group className="mb-3">
                      <Form.Label>Start Time</Form.Label>
                      <Form.Control
                        type="time"
                        value={newShift.start}
                        onChange={(e) =>
                          setNewShift({ ...newShift, start: e.target.value })
                        }
                      />
                    </Form.Group>
                  </Col>
                  <Col md={4}>
                    <Form.Group className="mb-3">
                      <Form.Label>End Time</Form.Label>
                      <Form.Control
                        type="time"
                        value={newShift.end}
                        onChange={(e) =>
                          setNewShift({ ...newShift, end: e.target.value })
                        }
                      />
                    </Form.Group>
                  </Col>
                </Row>
                <Button
                  variant="success"
                  className="w-100"
                  onClick={handleCreateShift}
                  disabled={
                    !selectedCaregiver ||
                    !newShift.date ||
                    !newShift.start ||
                    !newShift.end
                  }
                >
                  Create Shift Assignment
                </Button>
              </Card.Body>
            </Card>

            <Card className="shadow-sm">
              <Card.Header>Master Shift Schedule</Card.Header>
              <Table responsive striped hover className="mb-0">
                <thead className="table-light">
                  <tr>
                    <th>Caregiver Email</th>
                    <th>Date</th>
                    <th>Time</th>
                    <th>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {shifts.length > 0 ? (
                    shifts.map((s) => (
                      <tr key={s.id}>
                        {/* <td>{s.userId}</td> */}
                        <td>
                          {caregivers.find((c) => c.id === s.userId)?.email ||
                            `ID: ${s.userId}`}
                        </td>
                        <td>{s.date}</td>
                        <td>
                          {s.start.substring(0, 5)} - {s.end.substring(0, 5)}
                        </td>
                        <td>
                          <Button
                            variant="outline-danger"
                            size="sm"
                            onClick={() => handleDeleteShift(s.id)}
                          >
                            Remove
                          </Button>
                        </td>
                      </tr>
                    ))
                  ) : (
                    <tr>
                      <td colSpan="4" className="text-center">
                        No shifts scheduled.
                      </td>
                    </tr>
                  )}
                </tbody>
              </Table>
            </Card>
          </Col>
        </Row>
        </>
      ) : (
        /* CAREGIVER VIEW */
        <Card className="shadow-sm">
          <Card.Header className="bg-dark text-white">
            Upcoming Assignments
          </Card.Header>
          <Table responsive striped hover className="mb-0">
            <thead className="table-light">
              <tr>
                <th>Date</th>
                <th>Day</th>
                <th>Shift Time</th>
              </tr>
            </thead>
            <tbody>
              {shifts.length > 0 ? (
                shifts.map((s) => (
                  <tr key={s.id}>
                    <td>
                      <strong>{s.date}</strong>
                    </td>
                    <td>
                      {localDate(s.date).toLocaleDateString("en-US", {
                        weekday: "long",
                      })}
                    </td>
                    <td>
                      <Badge bg="primary">
                        {s.start.substring(0, 5)} - {s.end.substring(0, 5)}
                      </Badge>
                    </td>
                  </tr>
                ))
              ) : (
                <tr>
                  <td colSpan="3" className="text-center">
                    You have no shifts assigned yet.
                  </td>
                </tr>
              )}
            </tbody>
          </Table>
        </Card>
      )}
    </Container>
  );
}
