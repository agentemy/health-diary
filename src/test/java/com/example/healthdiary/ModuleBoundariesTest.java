package com.example.healthdiary;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleBoundariesTest {
    private static final String BASE = "com.example.healthdiary.";
    private static final String REST_CONTROLLER = "org.springframework.web.bind.annotation.RestController";
    private static final Pattern DEPENDENCY = Pattern.compile("^\\s+(\\S+)\\s+->\\s+(\\S+).*$");

    @Test
    void modulesUsePublicContractsAndHaveNoCycles() throws Exception {
        List<Edge> dependencies = dependencies();
        Set<String> controllers = new HashSet<>();
        for (Edge edge : dependencies) {
            if (edge.to().equals(REST_CONTROLLER)) controllers.add(edge.from());
        }
        assertTrue(controllers.contains(BASE + "report.Reports"), "Expected compiled REST controllers");

        List<String> violations = new ArrayList<>();
        Map<String, Set<String>> graph = new HashMap<>();
        for (Edge edge : dependencies) {
            if (!edge.to().startsWith(BASE)) continue;
            String source = module(edge.from());
            String target = module(edge.to());
            String targetType = edge.to().split("\\$", 2)[0];
            String sourceType = edge.from().split("\\$", 2)[0];
            if (controllers.contains(targetType) && !sourceType.equals(targetType)) {
                violations.add("Dependency on REST controller: " + edge);
            }
            if (source.equals(target) && edge.from().startsWith(BASE + source + ".api.")
                    && !edge.to().startsWith(BASE + target + ".api.")) {
                violations.add("Public contract depends on module implementation: " + edge);
            }
            if (source.equals(target)) continue;
            graph.computeIfAbsent(source, ignored -> new HashSet<>()).add(target);
            boolean sharedStorage = targetType.equals(BASE + "Records");
            if (!sharedStorage && !edge.to().startsWith(BASE + target + ".api.")) {
                violations.add("Dependency on module implementation: " + edge);
            }
        }
        assertTrue(violations.isEmpty(), () -> String.join("\n", violations));
        Set<String> checked = new HashSet<>();
        for (String module : graph.keySet()) visit(module, graph, new ArrayList<>(), checked);
    }

    private static List<Edge> dependencies() throws Exception {
        Path classes = Path.of(HealthDiaryApplication.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var tool = ToolProvider.findFirst("jdeps").orElseThrow(() -> new IllegalStateException("Tests require a JDK"));
        var output = new StringWriter();
        var errors = new StringWriter();
        int exit = tool.run(new PrintWriter(output), new PrintWriter(errors),
            "-verbose:class", "-filter:none", "--ignore-missing-deps", classes.toString());
        assertEquals(0, exit, errors.toString());
        return output.toString().lines().map(DEPENDENCY::matcher).filter(matcher -> matcher.matches())
            .filter(matcher -> matcher.group(1).startsWith(BASE))
            .map(matcher -> new Edge(matcher.group(1), matcher.group(2))).toList();
    }

    private static String module(String type) {
        String relative = type.substring(BASE.length());
        int separator = relative.indexOf('.');
        return separator < 0 ? "" : relative.substring(0, separator);
    }

    private static void visit(String module, Map<String, Set<String>> graph, List<String> path, Set<String> checked) {
        assertTrue(!path.contains(module), () -> "Module cycle: " + path + " -> " + module);
        if (checked.contains(module)) return;
        path.add(module);
        for (String dependency : graph.getOrDefault(module, Set.of())) visit(dependency, graph, path, checked);
        path.removeLast();
        checked.add(module);
    }

    private record Edge(String from, String to) {}
}
