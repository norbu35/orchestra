import React from 'react';
import { Card, ListGroup, Badge } from 'react-bootstrap';
import { FileCode, CheckCircle, Clock } from 'lucide-react';

const ArtifactViewer = ({ tasks }) => {
    // Get all artifacts from all tasks
    const allArtifacts = tasks.flatMap(t => 
        t.artifactNames.map(name => ({
            name,
            agent: t.agent,
            taskId: t.id
        }))
    );

    return (
        <Card className="shadow-sm">
            <Card.Header className="bg-light d-flex align-items-center">
                <FileCode size={20} className="me-2 text-success" />
                <span className="fw-bold">Artifacts & Files</span>
            </Card.Header>
            <ListGroup variant="flush">
                {allArtifacts.length === 0 && (
                    <ListGroup.Item className="text-center text-muted py-4">
                        No artifacts produced yet.
                    </ListGroup.Item>
                )}
                {allArtifacts.map((art, idx) => (
                    <ListGroup.Item key={idx} className="d-flex justify-content-between align-items-center py-3">
                        <div>
                            <div className="fw-bold text-truncate" style={{ maxWidth: '200px' }}>{art.name}</div>
                            <div className="text-muted small">Produced by: {art.agent}</div>
                        </div>
                        <Badge bg="success" pill>
                            <CheckCircle size={12} className="me-1" /> Ready
                        </Badge>
                    </ListGroup.Item>
                ))}
            </ListGroup>
        </Card>
    );
};

export default ArtifactViewer;
