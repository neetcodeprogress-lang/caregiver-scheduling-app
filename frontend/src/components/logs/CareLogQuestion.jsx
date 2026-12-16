import { useState } from "react";
import { Alert, Button, Card, Form, InputGroup, Spinner } from "react-bootstrap";
import { keycloak } from "../../keycloak";
import { API_URL } from "../../config";

const MAX_LENGTH = 500; // same limit as ai-service

// Lets anyone ask Claude a question about everyone's care logs from the last 30 days.
// One question, one answer (no follow-ups). Only sent on submit: every request is a paid Claude API call.
export default function CareLogQuestion() {
  const [question, setQuestion] = useState("");
  const [isLoading, setIsLoading] = useState(false);
  const [result, setResult] = useState(null); // { answer, logsUsed, days }
  const [error, setError] = useState(null);

  const ask = async (event) => {
    event.preventDefault();
    if (!question.trim() || isLoading) return;
    setIsLoading(true);
    setError(null);
    setResult(null);
    try {
      const res = await fetch(`${API_URL}/api/ai/carelog-question`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${keycloak.token}` },
        body: JSON.stringify({ question: question.trim() }),
      });
      if (!res.ok) {
        // ai-service sends a short plain-text reason, e.g. "Type a question first."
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
      <Form onSubmit={ask}>
        <Form.Label htmlFor="carelog-question">Ask Claude about the care logs</Form.Label>
        <InputGroup>
          <Form.Control
            id="carelog-question"
            placeholder="e.g. Why might she be waking up at night?"
            value={question}
            maxLength={MAX_LENGTH}
            onChange={(e) => setQuestion(e.target.value)}
            disabled={isLoading}
          />
          <Button type="submit" variant="dark" disabled={isLoading || !question.trim()}>
            {isLoading ? (
              <>
                <Spinner as="span" animation="border" size="sm" className="me-2" />
                Asking...
              </>
            ) : (
              "Ask"
            )}
          </Button>
        </InputGroup>
      </Form>

      {error && <Alert variant="danger" className="mt-3">{error}</Alert>}

      {result && result.logsUsed === 0 && (
        <Alert variant="secondary" className="mt-3">
          No care logs in the last {result.days} days, so there's nothing to answer from yet.
        </Alert>
      )}

      {result && result.logsUsed > 0 && (
        <Card className="mt-3">
          <Card.Body>
            {/* Plain text from Claude; pre-wrap keeps its line breaks and "-" lists */}
            <Card.Text style={{ whiteSpace: "pre-wrap" }}>{result.answer}</Card.Text>
            <small className="text-muted">
              Based on {result.logsUsed} logs from the last {result.days} days. Not medical advice.
            </small>
          </Card.Body>
        </Card>
      )}
    </section>
  );
}
