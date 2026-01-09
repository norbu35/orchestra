import React, { useState, useEffect, useRef } from 'react';
import { Card, Form, Button, InputGroup } from 'react-bootstrap';
import axios from 'axios';
import { Send, User, Bot } from 'lucide-react';

const ChatBox = ({ taskId, messages }) => {
    const [reply, setReply] = useState('');
    const [sending, setSending] = useState(false);
    const scrollRef = useRef(null);

    useEffect(() => {
        if (scrollRef.current) {
            scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
        }
    }, [messages]);

    const handleSend = async (e) => {
        e.preventDefault();
        if (!reply.trim() || sending) return;

        setSending(true);
        try {
            await axios.post(`/api/tasks/${taskId}/reply`, { taskId, content: reply });
            setReply('');
        } catch (error) {
            console.error('Failed to send reply:', error);
        } finally {
            setSending(false);
        }
    };

    return (
        <Card className="shadow-sm h-100">
            <Card.Header className="bg-light d-flex align-items-center">
                <Bot size={20} className="me-2 text-primary" />
                <span className="fw-bold">Agent Conversation</span>
            </Card.Header>
            <Card.Body 
                ref={scrollRef}
                className="overflow-auto bg-white p-3" 
                style={{ height: '500px' }}
            >
                {messages.length === 0 && (
                    <div className="text-center text-muted mt-5">
                        <p>Waiting for agent to initiate conversation...</p>
                    </div>
                )}
                {messages.map((msg, idx) => (
                    <div 
                        key={idx} 
                        className={`d-flex mb-3 ${msg.agentName === 'User' ? 'justify-content-end' : 'justify-content-start'}`}
                    >
                        <div 
                            className={`p-3 rounded shadow-sm ${
                                msg.agentName === 'User' 
                                ? 'bg-primary text-white' 
                                : 'bg-light border'
                            }`}
                            style={{ maxWidth: '80%' }}
                        >
                            <div className="small fw-bold mb-1 d-flex align-items-center">
                                {msg.agentName === 'User' ? <User size={14} className="me-1" /> : <Bot size={14} className="me-1" />}
                                {msg.agentName}
                            </div>
                            <div style={{ whiteSpace: 'pre-wrap' }}>{msg.content}</div>
                            <div className="x-small text-end mt-1 opacity-75" style={{ fontSize: '0.7rem' }}>
                                {new Date(msg.timestamp).toLocaleTimeString()}
                            </div>
                        </div>
                    </div>
                ))}
            </Card.Body>
            <Card.Footer className="bg-white border-top-0 p-3">
                <Form onSubmit={handleSend}>
                    <InputGroup size="lg">
                        <Form.Control
                            placeholder="Type your answer here..."
                            value={reply}
                            onChange={(e) => setReply(e.target.value)}
                            disabled={sending}
                        />
                        <Button variant="primary" type="submit" disabled={sending || !reply.trim()}>
                            <Send size={18} />
                        </Button>
                    </InputGroup>
                </Form>
            </Card.Footer>
        </Card>
    );
};

export default ChatBox;
