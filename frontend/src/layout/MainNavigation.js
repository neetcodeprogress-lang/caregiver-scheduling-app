//main nav bar at the top
// import 'bootstrap/dist/css/bootstrap.min.css';

import { Navbar, Button } from "react-bootstrap";

import { useContext } from "react";

import { Link } from "react-router-dom";
import { keycloak } from "../App";

function MainNavigation({ children }) {
  const handleLogout = () => {
    //Redirects to logout then home page
    keycloak.logout({
      redirectUri: window.location.origin,
    });
  };

  return (
    //bg -> background

    <Navbar bg="dark" data-bs-theme="dark">
      <Navbar.Brand as={Link} to="/">
        Home
      </Navbar.Brand>

      <Navbar.Brand as={Link} to="/logs">
        Logs
      </Navbar.Brand>

      <Navbar.Brand as={Link} to="/favorites">
        Schedule
      </Navbar.Brand>
      <Navbar.Collapse className="justify-content-end">
        <Button variant="outline-danger" size="sm" onClick={handleLogout}>
          Logout
        </Button>
      </Navbar.Collapse>
    </Navbar>
  );
}

export default MainNavigation;
