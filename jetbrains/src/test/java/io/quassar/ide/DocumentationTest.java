package io.quassar.ide;

import io.quassar.ide.documentation.*;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.nio.file.Files;
import java.io.ByteArrayOutputStream;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class DocumentationTest {
    private static final String SOURCE = """
        dsl metta
        !! <h2>Architecture</h2><table><tr><th>Step</th></tr><tr><td>Encode</td></tr></table>
        Concept Architecture
            !! <p>A section.</p>
            Concept Section
        !! <p>A layer.</p>
        Concept Layer as component
            !! <p>A dense layer.</p>
            sub Dense
                !! <p>Number of units.</p>
                def integer units
            sub Derived
        """;
    private static DocumentationIndex index() { return new DocumentationIndex(Map.of("definitions.tara",SOURCE)); }
    @Test void resolvesTypeDocumentation() { assertTrue(index().at("Architecture network",2).html().contains("<h2>Architecture")); }
    @Test void resolvesSubtypeDocumentation() { assertTrue(index().at("Dense layer",2).html().contains("A dense layer")); }
    @Test void inheritsDocumentationWithoutCopyingItIntoTheDeclaration() { assertTrue(index().at("Derived layer",2).html().contains("A layer")); }
    @Test void resolvesAPropertyInItsActualOwnerContext() { assertTrue(index().at("Dense(units=64) dense",8).html().contains("Number of units")); }
    @Test void resolvesNestedTypes() { String model="Architecture root\n    Section encoder"; assertTrue(index().at(model,model.indexOf("Section")+1).html().contains("A section")); }
    @Test void doesNotSelectTheFirstAmbiguousDefinition() { assertNull(new DocumentationIndex(Map.of("a","!! A\nConcept Item", "b","!! B\nConcept Item")).at("Item example",1)); }
    @Test void ignoresCommentsAndQuotedValues() {
        for (String text : new String[]{"// Architecture", "!! Architecture", "Item(title=\"Architecture\") item"}) assertNull(index().at(text,text.indexOf("Architecture")+1));
    }
    @Test void localDefinitionsTakePrecedenceOverPublishedDocumentation() {
        assertEquals("Local",new DocumentationIndex(Map.of("local","!! Local\nConcept Item"),Map.of("remote","!! Remote\nConcept Item")).at("Item example",1).html());
    }
    @Test void propertiesInheritTheirDocumentationFromTheDeclaredParentType() {
        var index=new DocumentationIndex(Map.of("definitions.tara","Concept Base\n    !! Base units\n    def integer units\n    sub Derived\n"));
        assertEquals("Base units",index.at("Derived(units=64) item",10).html());
    }
    @Test void htmlAdapterKeepsArchitectureLayoutAndRemovesActiveContent() {
        String html=DocumentationAdapters.HTML.render("<div style=\"display:flex;gap:12px;position:fixed\"><b>Architecture</b><script>alert(1)</script><img src=\"https://example.com/a.png\" onerror=\"x()\"></div>");
        assertTrue(html.contains("display:flex")); assertTrue(html.contains("gap:12px"));
        for(String forbidden:new String[]{"script","onerror","position:fixed","alert(1)"}) assertFalse(html.contains(forbidden),html);
    }
    @Test void markdownAdapterRetainsTablesAndImages() {
        String markdown=DocumentationAdapters.MARKDOWN.render("<table><tr><th>Stage</th></tr><tr><td>Encode</td></tr></table><img src=\"https://example.com/a.png\" alt=\"Diagram\">");
        assertTrue(markdown.contains("| Stage |")); assertTrue(markdown.contains("| Encode |")); assertTrue(markdown.contains("![Diagram]"));
    }
    @Test void readsDocumentationFromTheMavenModelSource() throws Exception {
        var root=Files.createTempDirectory("documentation-pom-");
        try {
            var pom=root.resolve("pom.xml");
            Files.writeString(pom,"<project><properties><dsl.version>1.0</dsl.version></properties><plugin><groupId>io.quassar</groupId><artifactId>maven-plugin</artifactId><configuration><input-model>https://site.test/models/dsl/${dsl.version}?x=1&amp;y=2</input-model></configuration></plugin></project>");
            assertEquals("https://site.test/models/dsl/1.0?x=1&y=2",DocumentationRepository.source(pom));
        } finally { Files.deleteIfExists(root.resolve("pom.xml"));Files.delete(root); }
    }
    @Test void zipDocumentationIsIndexedWithoutExtractingFiles() throws Exception {
        var bytes=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("../definitions.tara"));zip.write(SOURCE.getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();
        }
        var sources=DocumentationRepository.unzip(bytes.toByteArray(),"https://site.test/dsl.zip");
        assertTrue(new DocumentationIndex(sources).at("Architecture network",2).html().contains("<table>"));
    }
}
