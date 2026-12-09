package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.scopes.CallScopeProperties;
import com.guicedee.client.services.websocket.IGuicedWebSocket;
import com.guicedee.client.services.websocket.WebSocketMessageReceiver;
import com.guicedee.client.services.websocket.IWebSocketMessageReceiver;
import com.jwebmp.core.base.ajax.AjaxResponse;
import io.smallrye.mutiny.Uni;
import lombok.extern.java.Log;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_PARAMETER_KEY;
import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_TAB_KEY;

/**
 * Issues and recognises the per-tab session key.
 * <p>
 * Key contract: the server pushes a new key to the browser as {@code {"sessionStorage": {"sessionkey": "<uuid>"}}}
 * ({@link com.jwebmp.interception.services.StaticStrings#SESSION_STORAGE_TAB_KEY}) and the browser client simply
 * mirrors every pushed entry into {@code window.sessionStorage} under the same name. It then sends its whole
 * {@code window.sessionStorage} back with every message, so the key returns as {@code sessionkey}. Nothing in the
 * client renames it, therefore the receiver has to read {@code sessionkey}. The older
 * {@link com.jwebmp.interception.services.StaticStrings#SESSION_STORAGE_PARAMETER_KEY} ({@code sessionid}) is still
 * accepted as a fallback for callers that supply it themselves.
 */
@Log
public class SessionStorageWSMessageReceiver
        implements IWebSocketMessageReceiver<Void, SessionStorageWSMessageReceiver> {

    @Override
    public Set<String> messageNames() {
        Set<String> messageNames = new HashSet<>();
        messageNames.add("SessionStorage");
        return messageNames;
    }

    @Override
    public Uni<Void> receiveMessage(WebSocketMessageReceiver<?> messageReceiver) throws SecurityException {
        return Uni.createFrom()
                .item(messageReceiver)
                .onItem()
                .invoke(mr -> {
                    try {
                        Map<String, Object> map = mr.getData();
                        IGuicedWebSocket socket = IGuiceContext.get(IGuicedWebSocket.class);
                        boolean found = false;
                        CallScopeProperties callScopeProperties = IGuiceContext.get(CallScopeProperties.class);
                        if (map.containsKey("sessionStorage")) {
                            Map<String, Object> localStorage = (Map<String, Object>) map.get("sessionStorage");
                            if (localStorage.containsKey(SESSION_STORAGE_TAB_KEY)
                                    || localStorage.containsKey(SESSION_STORAGE_PARAMETER_KEY)) {
                                Object o = localStorage.get(SESSION_STORAGE_TAB_KEY);
                                if (o == null) {
                                    o = localStorage.get(SESSION_STORAGE_PARAMETER_KEY);
                                }
                                String sessionKey = validKey(o);
                                if (sessionKey == null) {
                                    sessionKey = UUID.randomUUID().toString();
                                    AjaxResponse<?> newKey = new AjaxResponse<>();
                                    newKey.getSessionStorage().put(SESSION_STORAGE_TAB_KEY, sessionKey);
                                    callScopeProperties.getProperties().put(SESSION_STORAGE_TAB_KEY, sessionKey);
                                    socket.broadcastMessage(sessionKey, newKey.toString());
                                }
                                socket.addToGroup(sessionKey);
                                SessionStorageWSMessageReceiver.log.log(
                                        Level.FINER, "Messaging web socket to session - " + sessionKey);
                                found = true;
                            }
                        }

                        if (!found) {
                            String sessionUUID = UUID.randomUUID().toString();
                            AjaxResponse<?> newKey = new AjaxResponse<>();
                            newKey.getSessionStorage().put(SESSION_STORAGE_TAB_KEY, sessionUUID);
                            callScopeProperties.getProperties().put(SESSION_STORAGE_TAB_KEY, sessionUUID);
                            socket.addToGroup(sessionUUID);
                            socket.broadcastMessage(sessionUUID, newKey.toString());
                        }
                    } catch (Exception e) {
                        SessionStorageWSMessageReceiver.log.log(
                                Level.WARNING, "Unable to check for session storage key", e);
                    }
                })
                .replaceWithVoid();
    }

    /**
     * The key a browser sends back only counts when it is a canonical UUID, the form this plugin issues. The key
     * becomes the name of a socket broadcast group, so anything else (another group's name, a number, a nested
     * object, blank text) must not be joined; the caller then treats the browser as one without a key and issues it
     * a fresh one, which overwrites the bad value in its storage.
     *
     * @param value the entry the browser sent
     * @return the lower-case canonical UUID text, or null when the entry is not a UUID
     */
    static String validKey(Object value) {
        if (!(value instanceof String text) || text.length() != 36) {
            return null;
        }
        for (int i = 0; i < 36; i++) {
            char c = text.charAt(i);
            boolean dash = i == 8 || i == 13 || i == 18 || i == 23;
            if (dash ? c != '-' : (c > 127 || Character.digit(c, 16) < 0)) {
                return null;
            }
        }
        return UUID.fromString(text).toString();
    }
}
