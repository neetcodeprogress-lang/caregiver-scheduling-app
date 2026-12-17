import { useState, useEffect, useCallback } from "react";
import { Button } from "react-bootstrap";
import LogList from "../components/logs/LogList";
import { keycloak } from "../keycloak";
import { API_URL } from "../config";
import CareLogModal from "../components/logs/CareLogModal";
import CareLogQuestion from "../components/logs/CareLogQuestion";
import CareLogSuggestions from "../components/logs/CareLogSuggestions";

export default function AllLogs({ localUser }) {
  // Managers read every log but don't write them (the backend also refuses with 403)
  const canWrite = localUser?.title?.toUpperCase() === "CAREGIVER";
  const [isLoading, setIsLoading] = useState(true);
  const [loadedLogs, setLoadedLogs] = useState([]);
  const [showModal, setShowModal] = useState(false);

  //change from useEffect to callback so can call it after saving a new log
  const fetchLogs = useCallback(() => {
    setIsLoading(true);

    fetch(`${API_URL}/api/carelog`, {
      method: "GET",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${keycloak.token}`,
      },
    })
      .then((response) => {
        if (!response.ok) {
          return response.text().then((text) => {
            throw new Error(`Status ${response.status}: ${text}`);
          });
        }
        return response.json();
      })
      .then((data) => {
        setLoadedLogs(data);
        setIsLoading(false);
      });
  }, []);

  useEffect(() => {
    fetchLogs();
  }, [fetchLogs]);

  if (isLoading) {
    return (
      <section>
        <p>Loading...</p>
      </section>
    );
  }

  return (
    <section className="container mt-4">
      <div className="d-flex justify-content-between align-items-center mb-3">
        <h2>Care Giver Logs</h2>
        {canWrite && (
          <Button variant="outline-dark" onClick={() => setShowModal(true)}>
            Create new log
          </Button>
        )}
      </div>

      <CareLogQuestion />
      <CareLogSuggestions />

      {isLoading ? <p>Loading...</p> : <LogList logs={loadedLogs} />}

      {canWrite && (
        <CareLogModal
          show={showModal}
          handleClose={() => setShowModal(false)}
          onSuccess={fetchLogs} //refresh list after saving
        />
      )}
    </section>
  );
}
