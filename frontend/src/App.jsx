import React, { useState } from 'react';
import { Navbar, Container } from 'react-bootstrap';
import WorkflowInitiator from './components/WorkflowInitiator';
import WorkflowConsole from './components/WorkflowConsole';
import { Terminal } from 'lucide-react';

function App() {
  const [workflowId, setWorkflowId] = useState(null);

  return (
    <div className="min-vh-100 bg-light">
      <Navbar bg="dark" variant="dark" expand="lg" className="shadow-sm">
        <Container>
          <Navbar.Brand href="#home" className="d-flex align-items-center fw-bold">
            <Terminal className="me-2" />
            ORCHESTRA <span className="text-primary ms-2">| CONTROL PLANE</span>
          </Navbar.Brand>
          {workflowId && (
            <Navbar.Toggle aria-controls="basic-navbar-nav" />
          )}
          <Navbar.Collapse className="justify-content-end">
            <Navbar.Text>
              v1.0.0-alpha
            </Navbar.Text>
          </Navbar.Collapse>
        </Container>
      </Navbar>

      <main>
        {!workflowId ? (
          <WorkflowInitiator onWorkflowStarted={setWorkflowId} />
        ) : (
          <WorkflowConsole workflowId={workflowId} />
        )}
      </main>
    </div>
  );
}

export default App;