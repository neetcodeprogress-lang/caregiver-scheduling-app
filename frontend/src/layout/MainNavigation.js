//main nav bar at the top
// import 'bootstrap/dist/css/bootstrap.min.css';

import { Navbar } from "react-bootstrap";

import { useContext } from "react";

import { Link } from "react-router-dom";

function MainNavigation({ children }) {
  return (
    //bg -> background
    //variant -> color of text, like Vehicle Catalog below
    <Navbar bg="dark" data-bs-theme="dark">
      {/* <Navbar.Brand>Vehicle Catalog</Navbar.Brand> */}
      <Navbar.Brand as={Link} to="/">
        Home
      </Navbar.Brand>

      <Navbar.Brand as={Link} to="/logs">
        Logs
      </Navbar.Brand>

      <Navbar.Brand as={Link} to="/favorites">
        Schedule
      </Navbar.Brand>
    </Navbar>
  );
}

export default MainNavigation;
