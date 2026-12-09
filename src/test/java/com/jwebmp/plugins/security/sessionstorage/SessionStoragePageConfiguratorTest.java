package com.jwebmp.plugins.security.sessionstorage;

import com.jwebmp.core.Page;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootConstructorBody;
import com.jwebmp.core.base.angular.client.annotations.boot.NgBootConstructorParameter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SessionStoragePageConfiguratorTest {
    @Test
    void isOnByDefaultAndCanBeSwitchedOff() {
        SessionStoragePageConfigurator configurator = new SessionStoragePageConfigurator();
        assertTrue(configurator.isSessionStorage());
        assertTrue(configurator.enabled());

        configurator.setSessionStorage(false);

        assertFalse(configurator.isSessionStorage());
        assertFalse(configurator.enabled(), "the page framework asks enabled() before applying a configurator");

        configurator.setSessionStorage(true);
        assertTrue(configurator.enabled());
    }

    @Test
    void configuringAPageHandsTheSamePageBack() {
        Page<?> page = new Page<>();
        assertSame(page, new SessionStoragePageConfigurator().configure(page));
    }

    @Test
    void theAngularBootCodeInjectsTheSocketServiceAndAnnouncesSessionStorageToTheServer() {
        NgBootConstructorParameter parameter =
                SessionStoragePageConfigurator.class.getAnnotation(NgBootConstructorParameter.class);
        assertEquals("private socketClientService : SocketClientService", parameter.value());

        NgBootConstructorBody body = SessionStoragePageConfigurator.class.getAnnotation(NgBootConstructorBody.class);
        assertEquals("this.socketClientService.send('SessionStorage',{},'sessionStorage');", body.value());
        assertTrue(body.value().startsWith("this.socketClientService."));
        assertTrue(body.sortOrder() > 5, "runs after the local storage announcement (sortOrder 5)");
    }
}
