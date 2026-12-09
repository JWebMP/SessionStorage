package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.google.inject.Provider;
import com.guicedee.client.IGuiceContext;
import com.jwebmp.core.base.ajax.AjaxCall;

import java.util.UUID;

import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_PARAMETER_KEY;
import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_TAB_KEY;

public class SessionStorageStringProvider implements Provider<String> {
    @Override
    public String get() {
        AjaxCall<?> call = IGuiceContext.get(AjaxCall.class);
        com.jwebmp.core.base.ajax.AjaxResponse<?> response =
                IGuiceContext.get(com.jwebmp.core.base.ajax.AjaxResponse.class);
        UUID uuid = null;
        if (call.getSessionStorage().isEmpty()) {
            return null;
        }

        // the browser sends back the key under the name the server pushed it with: SESSION_STORAGE_TAB_KEY
        if (call.getSessionStorage().containsKey(SESSION_STORAGE_TAB_KEY)) {
            return call.getSessionStorage().get(SESSION_STORAGE_TAB_KEY);
        }
        // legacy name, still accepted when a caller supplies it
        if (call.getSessionStorage().containsKey(SESSION_STORAGE_PARAMETER_KEY)) {
            return call.getSessionStorage().get(SESSION_STORAGE_PARAMETER_KEY);
        }

        uuid = UUID.randomUUID();
        call.getSessionStorage().put(SESSION_STORAGE_TAB_KEY, uuid.toString());
        // the browser stores whatever name is pushed, so push the name that will be read back
        response.getSessionStorage().put(SESSION_STORAGE_TAB_KEY, uuid.toString());

        return uuid.toString();
    }
}
