import { useState, useRef, useEffect } from "react";

import { Routes, Route } from "react-router-dom";
import Keycloak from 'keycloak-js';

// pages
import Home from "./pages/Home";
import AllLogs from "./pages/AllLogs";

import Layout from "./layout/Layout";

//found in .env file
export const keycloak = new Keycloak({
  url: process.env.REACT_APP_KEYCLOAK_URL,
  realm: process.env.REACT_APP_KEYCLOAK_REALM,
  clientId: process.env.REACT_APP_KEYCLOAK_CLIENT_ID,
});
function App() {

  const [authenticated, setAuthenticated] = useState(false);
  const isInitialized = useRef(false);

  useEffect(() => {
    
    if(isInitialized.current) return;
    isInitialized.current = true;

    keycloak.init({
      onLoad: 'login-required',
      checkLoginIframe: false,
      pkceMethod: 'S256'
    }).then((res) => {
      setAuthenticated(res);
    }).catch((err) => {
      console.error("Keycloak initialization failed", err);
    });
  }, []);

  //show loading screen/state until Keycloak confirms authentication
  if(!authenticated) {
    return <div className="text-center mt-5">Loading secure session</div>
  }

  return (
    <Layout>
      <Routes>
        <Route path="/" element={<Home/>}/>
        <Route path="/logs" element={<AllLogs/>}/>
      </Routes>
    </Layout>
  );
}

export default App;
