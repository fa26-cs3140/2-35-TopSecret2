package control;

import model.*;

import java.util.List;

public class MessageManager {
    protected DataStoreInterface dataStore;

    // Event-driven (d): whoever keeps the unread state
    // registers here. A send fires onMessageSent and a read
    // fires onMessageRead, both after the store write
    // succeeds, so a failed write never notifies.
    public interface MessageListener {
        void onMessageSent(Agent recipient);
        void onMessageRead(Agent recipient);
    }

    private MessageListener listener;

    public MessageManager(DataStoreInterface dataStore) {
        this.dataStore = dataStore;
    }

    public void setMessageListener(MessageListener listener) {
        this.listener = listener;
    }

    public Message createMessage(User sender, Agent recipient, String contents) throws TopSecretException {
        Message newMessage = new Message(sender,
                recipient,
                contents);

        try {
            dataStore.addMessage(newMessage);
        } catch (IllegalArgumentException e) {
            throw new TopSecretException(e.getMessage());
        }

        if (listener != null) {
            listener.onMessageSent(recipient);
        }

        return newMessage;
    }

    public List<Message> retrieveMessages(Agent agent) throws TopSecretException {
        List<Message> availableMessages;

        try {
            availableMessages = dataStore.listMessagesForAgent(agent);
        } catch (IllegalStateException e) {
            throw new TopSecretException(e.getMessage());
        }

        return availableMessages;
    }

    /**
     * changes the read status of a message to true
     * @param msg
     * @throws TopSecretException
     * @return The updated message
     */
    public Message readMessage(Message msg) throws TopSecretException {
        Message newMsg = new Message(msg.getMessageID(),msg.getSender(),msg.getRecipient(),msg.getMessageContent(),true);
        dataStore.updateMessage(newMsg);
        if (listener != null) {
            listener.onMessageRead(msg.getRecipient());
        }
        return newMsg;
    }
}
