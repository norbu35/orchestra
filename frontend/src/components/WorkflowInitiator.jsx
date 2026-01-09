import React, { useState } from 'react';
import { Card, Form, Button, Container, Row, Col } from 'react-bootstrap';
import axios from 'axios';

const WorkflowInitiator = ({ onWorkflowStarted }) => {
    const [goal, setGoal] = useState('');
    const [loading, setLoading] = useState(false);

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!goal.trim()) return;

        setLoading(true);
        try {
            const response = await axios.post('/api/workflows', { goal });
            onWorkflowStarted(response.data.id);
        } catch (error) {
            console.error('Failed to start workflow:', error);
            alert('Failed to start workflow. Is the backend running?');
        } finally {
            setLoading(false);
        }
    };

    return (
        <Container className="mt-5">
            <Row className="justify-content-center">
                <Col md={8}>
                    <Card className="shadow">
                        <Card.Header className="bg-primary text-white">
                            <h4 className="mb-0">Orchestra - Project Initializer</h4>
                        </Card.Header>
                        <Card.Body className="p-4">
                            <Form onSubmit={handleSubmit}>
                                <Form.Group className="mb-4">
                                    <Form.Label className="h5">What would you like to build?</Form.Label>
                                    <Form.Control
                                        as="textarea"
                                        rows={4}
                                        placeholder="Describe your project goals, constraints, and requirements..."
                                        value={goal}
                                        onChange={(e) => setGoal(e.target.value)}
                                        disabled={loading}
                                    />
                                    <Form.Text className="text-muted">
                                        The Oracle agent will interview you to refine these requirements.
                                    </Form.Text>
                                </Form.Group>
                                <div className="d-grid">
                                    <Button variant="primary" size="lg" type="submit" disabled={loading || !goal.trim()}>
                                        {loading ? 'Initializing Agent...' : 'Ignite Engine'}
                                    </Button>
                                </div>
                            </Form>
                        </Card.Body>
                    </Card>
                </Col>
            </Row>
        </Container>
    );
};

export default WorkflowInitiator;
