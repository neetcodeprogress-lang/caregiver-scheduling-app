//main nav bar at the top
// import 'bootstrap/dist/css/bootstrap.min.css';

import { Navbar, Button } from "react-bootstrap";

import { useContext } from "react";

import { Link } from "react-router-dom";
import { keycloak } from "../../keycloak";

function MainNavigation(props) {
  const handleLogout = () => {
    //Redirects to logout then home page
    keycloak.logout({
      redirectUri: window.location.origin,
    });
  };

  //if user is missing, avoid title error
  if (!props.localUser) {
    return null;
  }

  return (
    //bg -> background

    <Navbar bg="dark" data-bs-theme="dark">
      <Navbar.Brand as={Link} to="/">
        Home
      </Navbar.Brand>

      <Navbar.Brand as={Link} to="/logs">
        Logs
      </Navbar.Brand>

      {props.localUser.title?.toUpperCase() === "CAREGIVER" && (
        <Navbar.Brand as={Link} to="/availability">
          My Availability
        </Navbar.Brand>
      )}

      {/* {props.localUser.title?.toUpperCase() === "MANAGER" && (
      )} */}

      <Navbar.Brand as={Link} to="/shifts">
        Shifts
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
