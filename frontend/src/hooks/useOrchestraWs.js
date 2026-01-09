import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

export const useOrchestraWs = (taskId, workflowId, onWorkflowUpdate) => {
    const [messages, setMessages] = useState([]);
    const [isConnected, setIsConnected] = useState(false);
    const stompClient = useRef(null);

    useEffect(() => {
        const socket = new SockJS('/ws-orchestra');
        const client = new Client({
            webSocketFactory: () => socket,
            onConnect: () => {
                setIsConnected(true);
                
                if (taskId) {
                    client.subscribe(`/topic/tasks/${taskId}/chat`, (message) => {
                        const payload = JSON.parse(message.body);
                        setMessages((prev) => [...prev, payload]);
                    });
                }

                if (workflowId && onWorkflowUpdate) {
                    client.subscribe(`/topic/workflows/${workflowId}`, (message) => {
                        onWorkflowUpdate(JSON.parse(message.body));
                    });
                }
            },
            onDisconnect: () => {
                setIsConnected(false);
            },
        });

        client.activate();
        stompClient.current = client;

        return () => {
            if (stompClient.current) {
                stompClient.current.deactivate();
            }
        };
    }, [taskId, workflowId]);

    return { messages, isConnected, setMessages };
};
