import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { Button } from "react-bootstrap";
import LogList from "../logs/LogList";
import { keycloak } from "../App";

export default function AllLogs() {
  const [isLoading, setIsLoading] = useState(true);
  const [loadedLogs, setLoadedLogs] = useState([]);

  useEffect(() => {
    setIsLoading(true);

    fetch("http://localhost:8181/api/carelog", {
      method: "GET",
      headers: {
        "Content-Type": "application/json",
        "Authorization": `Bearer ${keycloak.token}`
      },
    })
      .then((response) => {
        if(!response.ok) {
            return response.text().then(text => {throw new Error(`Status ${response.status}: ${text}`)});
        }
        return response.json();
      })
      .then((data) => {
        //check console see what this says
        console.log("Data received: " , data);
        setLoadedLogs(data);
        setIsLoading(false);
      });
  }, []);

  if(isLoading) {
    return (
        <section>
            <p>Loading...</p>
        </section>
    );
  }

  return (
    <section>
        <h2>Care Giver Logs</h2>
        <LogList logs={loadedLogs}/>
        <Button variant="outline-dark">Enter new log</Button>
    </section>
  );
}
