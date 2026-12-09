package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.scopes.CallScopeProperties;
import com.guicedee.client.services.websocket.WebSocketMessageReceiver;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootConstructorBody;
import com.jwebmp.plugins.security.sessionstorage.SessionStoragePageConfigurator;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_PARAMETER_KEY;
import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_TAB_KEY;
import static org.junit.jupiter.api.Assertions.*;

/** The TypeScript the configurator emits and the Java receiver have to agree on the message name and payload field. */
class SessionStorageBootContractTest {
    @Test
    void theMessageTheBrowserSendsIsOneTheReceiverHandlesAndItsPayloadFieldIsUnderstood() throws Exception {
        String body = SessionStoragePageConfigurator.class.getAnnotation(NgBootConstructorBody.class).value();
        Matcher send = Pattern.compile("send\\('([^']+)',\\{\\},'([^']+)'\\)").matcher(body);
        assertTrue(send.find(), body);
        String messageName = send.group(1);
        String payloadField = send.group(2);

        SessionStorageWSMessageReceiver receiver = new SessionStorageWSMessageReceiver();
        assertTrue(receiver.messageNames().contains(messageName));

        CallScopeFixture.inCallScope(() -> {
            // an unrecognised field name would be treated as "no session storage" and a new tab key would be pushed
            Map<String, Object> known = new HashMap<>();
            known.put(SESSION_STORAGE_PARAMETER_KEY, "tab-known");
            Map<String, Object> data = new HashMap<>();
            data.put(payloadField, known);

            receiver.receiveMessage(new WebSocketMessageReceiver<>(messageName, data)).await().indefinitely();

            assertTrue(CallScopeFixture.published().isEmpty(), "a browser that already has a key is not issued another");
            assertNull(IGuiceContext.get(CallScopeProperties.class).getProperties().get(SESSION_STORAGE_TAB_KEY));
        });
    }
}
