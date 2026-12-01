package io.quassar.ide.documentation;

/** Adapts the original DSL documentation to a client's presentation format. */
@FunctionalInterface
public interface DocumentationAdapter {
    String render(String source);
}
