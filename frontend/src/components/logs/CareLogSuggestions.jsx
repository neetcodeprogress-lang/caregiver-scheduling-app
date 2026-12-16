import { useState } from "react";
import { Alert, Badge, Button, Card, Spinner } from "react-bootstrap";
import { keycloak } from "../../keycloak";
import { API_URL } from "../../config";

// Asks ai-service for suggestions based on everyone's care logs from the last 30 days.
// Only on a button click: every request is a paid Claude API call.
export default function CareLogSuggestions() {
  const [isLoading, setIsLoading] = useState(false);
  const [result, setResult] = useState(null); // { suggestions, logsUsed, days }
  const [error, setError] = useState(null);

  const askClaude = async () => {
    setIsLoading(true);
    setError(null);
    try {
      const res = await fetch(`${API_URL}/api/ai/carelog-suggestions`, {
        method: "POST",
        headers: { Authorization: `Bearer ${keycloak.token}` },
      });
      if (!res.ok) {
        // ai-service sends a short plain-text reason, e.g. "Claude is unavailable right now..."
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

  return (
    <section className="mb-4">
      <div className="d-flex align-items-center gap-3 mb-3">
        <Button variant="dark" onClick={askClaude} disabled={isLoading}>
          {isLoading ? (
            <>
              <Spinner as="span" animation="border" size="sm" className="me-2" />
              Asking Claude...
            </>
          ) : (
            "Suggest ideas"
          )}
        </Button>
        <small className="text-muted">
          Claude reads everyone's logs from the last 30 days and suggests meals, habits and routines to try.
        </small>
      </div>

      {error && <Alert variant="danger">{error}</Alert>}

      {result && !error && result.logsUsed === 0 && (
        <Alert variant="secondary">No care logs in the last {result.days} days, so there's nothing to base suggestions on yet.</Alert>
      )}

      {result && !error && result.suggestions.length > 0 && (
        <>
          <p className="text-muted mb-2">
            Based on {result.logsUsed} logs from the last {result.days} days. Suggestions only, not medical advice.
          </p>
          <div className="row g-3">
            {result.suggestions.map((s, i) => (
              <div className="col-md-6 col-lg-4" key={i}>
                <Card className="h-100">
                  <Card.Body>
                    <Badge bg="secondary" className="mb-2">{s.category}</Badge>
                    <Card.Title as="h5">{s.title}</Card.Title>
                    <Card.Text>{s.reason}</Card.Text>
                  </Card.Body>
                </Card>
              </div>
            ))}
          </div>
        </>
      )}
    </section>
  );
}
