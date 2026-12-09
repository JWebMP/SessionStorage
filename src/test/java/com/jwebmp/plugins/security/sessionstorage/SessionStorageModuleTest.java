package com.jwebmp.plugins.security.sessionstorage;

import com.jwebmp.plugins.security.sessionstorage.implementations.SessionStorageExclusionModule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The module descriptor, the classpath service files and the scan exclusions have to describe the same plugin. */
class SessionStorageModuleTest {
    private static final Module MODULE = SessionStoragePageConfigurator.class.getModule();

    @Test
    void runsAsTheNamedModule() {
        assertTrue(MODULE.isNamed());
        assertEquals("com.jwebmp.plugins.security.sessionstorage", MODULE.getName());
    }

    @Test
    void everyServiceTheDescriptorProvidesHasMatchingClasspathServiceFile() throws IOException {
        List<ModuleDescriptor.Provides> provides =
                new ArrayList<>(MODULE.getDescriptor().provides());
        assertTrue(provides.size() >= 5, "page configurator, receiver, binder and two exclusions");
        for (ModuleDescriptor.Provides entry : provides) {
            try (var in = SessionStoragePageConfigurator.class.getResourceAsStream("/META-INF/services/" + entry.service())) {
                assertNotNull(in, "classpath users need META-INF/services/" + entry.service());
                List<String> listed = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                        .lines()
                        .map(String::trim)
                        .filter(line -> !line.isEmpty())
                        .toList();
                assertEquals(entry.providers().stream().sorted().toList(), listed.stream().sorted().toList(), entry.service());
            }
        }
    }

    @Test
    void everyProvidedClassCanBeCreatedByTheServiceLoader() throws Exception {
        for (ModuleDescriptor.Provides entry : MODULE.getDescriptor().provides()) {
            Class<?> service = Class.forName(entry.service(), false, getClass().getClassLoader());
            for (String provider : entry.providers()) {
                Class<?> type = Class.forName(provider);
                assertTrue(service.isAssignableFrom(type), provider + " must implement " + service.getName());
                assertNotNull(type.getConstructor().newInstance());
            }
        }
    }

    @Test
    void scanExclusionsNameThisModuleAndThisArtifactsJarOnly() throws IOException {
        SessionStorageExclusionModule exclusions = new SessionStorageExclusionModule();
        assertEquals(java.util.Set.of(MODULE.getName()), exclusions.excludeModules());

        String pom = Files.readString(Path.of("pom.xml"));
        String artifactId = first(pom, "<artifactId>(sessionstorage)</artifactId>");
        String version = first(pom, "<artifactId>sessionstorage</artifactId>\\s*<packaging>jar</packaging>\\s*<version>([^<]+)</version>");

        var matchers = exclusions.excludeJars().stream()
                .map(pattern -> FileSystems.getDefault().getPathMatcher("glob:" + pattern))
                .toList();
        assertTrue(matchers.stream().anyMatch(m -> m.matches(Path.of(artifactId + "-" + version + ".jar"))),
                "the built jar must be excluded from scanning");
        assertTrue(matchers.stream().anyMatch(m -> m.matches(Path.of(artifactId + ".jar"))));
        assertFalse(matchers.stream().anyMatch(m -> m.matches(Path.of("localstorage-" + version + ".jar"))),
                "only this plugin's jar may be excluded");
        assertFalse(matchers.stream().anyMatch(m -> m.matches(Path.of("sessionstorage-extras-" + version + ".jar"))));
    }

    private static String first(String text, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(text);
        assertTrue(matcher.find(), regex);
        return matcher.group(1);
    }
}
