import { useState, useRef, useEffect } from "react";

import { Routes, Route } from "react-router-dom";
import Keycloak from "keycloak-js";

// pages
import Home from "./pages/Home";
import AllLogs from "./pages/AllLogs";
import Availability from "./pages/Availability";
import ShiftManager from "./pages/Shift";

import Layout from "./layout/Layout";

//found in .env file
export const keycloak = new Keycloak({
  url: process.env.REACT_APP_KEYCLOAK_URL,
  realm: process.env.REACT_APP_KEYCLOAK_REALM,
  clientId: process.env.REACT_APP_KEYCLOAK_CLIENT_ID,
});
function App() {
  const [authenticated, setAuthenticated] = useState(false);
  const [localUser, setLocalUser] = useState(null);
  const isInitialized = useRef(false);

  //initialize keycloak
  useEffect(() => {
    if (isInitialized.current) return;
    isInitialized.current = true;

    keycloak
      .init({
        onLoad: "login-required",
        checkLoginIframe: false,
        pkceMethod: "S256",
      })
      .then((res) => {
        setAuthenticated(res);
      })
      .catch((err) => {
        console.error("Keycloak initialization failed", err);
      });
  }, []);

  //jit sync
  useEffect(() => {
    //fetch if authenticated and haven't loaded user yet
    if (authenticated && !localUser) {
      // We call 'profile' without an ID because the
      // Gateway/Backend identifies us via the Token headers.
      fetch("http://localhost:8181/api/user/profile", {
        headers: {
          Authorization: `Bearer ${keycloak.token}`,
        },
      })
        .then((res) => res.json())
        .then((userData) => {
          console.log("User synced and loaded:", userData);
          setLocalUser(userData); // should now have user
        });
    }
  }, [authenticated, localUser]);

  //show loading screen until keycloak and db sync are done
  if (!authenticated || !localUser) {
    return <div className="text-center mt-5">Loading secure session...</div>;
  }

  return (
    <Layout localUser={localUser}>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/logs" element={<AllLogs localUser={localUser} />} />
        {/* if caregiver, can access availability */}
        {localUser.title === "CAREGIVER" && (
          <Route
            path="/availability"
            element={<Availability localUser={localUser} />}
          />
        )}
        {/* if manager, accesses shift */}
        {/* {localUser.title === "MANAGER" && ( */}
          <Route path="/shifts" element={<ShiftManager localUser={localUser} />} />
        {/* // )} */}
      </Routes>
    </Layout>
  );
}

export default App;
