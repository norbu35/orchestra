import React, { useState, useEffect, useCallback } from 'react';
import { Container, Row, Col, Card, ProgressBar, Spinner, ListGroup, Badge } from 'react-bootstrap';
import axios from 'axios';
import { useOrchestraWs } from '../hooks/useOrchestraWs';
import ChatBox from './ChatBox';
import ArtifactViewer from './ArtifactViewer';
import { Layers, Activity, CheckCircle, Circle, Bot } from 'lucide-react';

const WorkflowConsole = ({ workflowId }) => {
    const [workflow, setWorkflow] = useState(null);
    const [loading, setLoading] = useState(true);

    const fetchStatus = useCallback(async () => {
        try {
            const response = await axios.get(`/api/workflows/${workflowId}`);
            setWorkflow(response.data);
        } catch (error) {
            console.error('Failed to fetch workflow status:', error);
        } finally {
            setLoading(false);
        }
    }, [workflowId]);

    useEffect(() => {
        fetchStatus();
    }, [fetchStatus]);

    // Find the currently active task (the one that is IN_PROGRESS or the last one created)
    const activeTask = workflow?.tasks?.find(t => t.status === 'IN_PROGRESS') 
                     || (workflow?.tasks?.length > 0 ? workflow.tasks[workflow.tasks.length - 1] : null);

    // Subscribe to WebSocket for the active task and workflow updates
    const { messages, setMessages } = useOrchestraWs(activeTask?.id, workflowId, () => {
        // When workflow updates, refetch full status
        fetchStatus();
    });

    // Reset messages if active task changes
    useEffect(() => {
        setMessages([]);
    }, [activeTask?.id, setMessages]);

    if (loading || !workflow) {
        return (
            <div className="text-center mt-5">
                <Spinner animation="border" variant="primary" />
                <p className="mt-2 text-muted">Loading Engine State...</p>
            </div>
        );
    }

    const isCompleted = workflow.status === 'COMPLETED';

    return (
        <Container fluid className="mt-4 px-4 pb-5">
            <Row className="mb-4 align-items-center">
                <Col>
                    <h2 className="d-flex align-items-center">
                        <Activity className="me-2 text-primary" />
                        {workflow.title}
                        {isCompleted && <Badge bg="success" className="ms-3">COMPLETED</Badge>}
                    </h2>
                    <p className="text-muted mb-0">{workflow.goal}</p>
                </Col>
            </Row>

            <Row>
                {/* Left Column: Task Pipeline */}
                <Col md={3}>
                    <Card className="shadow-sm mb-4">
                        <Card.Header className="bg-light d-flex align-items-center">
                            <Layers size={20} className="me-2 text-primary" />
                            <span className="fw-bold">Task Pipeline</span>
                        </Card.Header>
                        <ListGroup variant="flush">
                            {workflow.tasks.map((task) => (
                                <ListGroup.Item 
                                    key={task.id} 
                                    className={`d-flex align-items-center py-3 ${task.id === activeTask?.id ? 'bg-light fw-bold border-start border-primary border-4' : ''}`}
                                >
                                    <div className="me-3">
                                        {task.status === 'COMPLETED' ? (
                                            <CheckCircle className="text-success" size={20} />
                                        ) : task.status === 'IN_PROGRESS' ? (
                                            <Spinner animation="grow" size="sm" variant="primary" />
                                        ) : (
                                            <Circle className="text-muted" size={20} />
                                        )}
                                    </div>
                                    <div>
                                        <div className="small text-uppercase text-muted" style={{ fontSize: '0.65rem' }}>{task.agent}</div>
                                        <div className="text-truncate" style={{ maxWidth: '150px' }}>{task.title}</div>
                                    </div>
                                </ListGroup.Item>
                            ))}
                        </ListGroup>
                    </Card>
                    
                    <ArtifactViewer tasks={workflow.tasks} />
                </Col>

                {/* Right Column: Interaction & Output */}
                <Col md={9}>
                    {activeTask ? (
                        <ChatBox taskId={activeTask.id} messages={messages} />
                    ) : (
                        <Card className="p-5 text-center shadow-sm">
                            <Bot size={48} className="mx-auto mb-3 text-muted" />
                            <h4>Initialization in progress...</h4>
                            <p className="text-muted">The system is warming up and preparing the first agent.</p>
                        </Card>
                    )}
                </Col>
            </Row>
        </Container>
    );
};

export default WorkflowConsole;
