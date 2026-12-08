/*
 * Copyright (c) 2026 WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.graphql.cmd.generator;

import io.ballerina.graphql.cmd.config.BalGraphqlConfig;
import io.ballerina.graphql.cmd.config.BalGraphqlConfigReader;
import io.ballerina.graphql.common.MockGraphqlServer;
import io.ballerina.graphql.exception.GenerationException;
import io.ballerina.graphql.exception.ParseException;
import org.apache.commons.io.FileUtils;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

import static io.ballerina.graphql.common.TestUtils.createBallerinaPackage;

/**
 * This class is used to test that ServiceGeneration and ClientGeneration correctly resolve a schema (and, for
 * client generation, documents) from a balGraphQL.toml configuration file, rather than from the input path itself.
 */
public class BalGraphqlConfigGenerationTest {

    private static final Path CONFIG_DIR = Paths.get("src/test/resources/balGraphqlConfigs").toAbsolutePath();
    private static final OverwritePrompt NOT_INTERACTIVE = question -> Optional.empty();
    private static final String INVALID_SDL = "type Query {\n  broken(: String\n}\n";

    private Path outputPath;
    private MockGraphqlServer server;

    /**
     * Starts a local HTTP server standing in for remote schema sources: a hosted SDL file for the "url" source
     * and a GraphQL endpoint answering introspection queries for the "introspection" source, plus malformed
     * responses for the failure cases. Paths with no handler respond with 404.
     */
    @BeforeClass
    public void startServer() throws IOException {
        String sdl = Files.readString(CONFIG_DIR.resolve("schema.graphql"));
        server = new MockGraphqlServer()
                .respond("/schema.graphql", 200, sdl)
                .respond("/bad.graphql", 200, INVALID_SDL)
                .respondWithIntrospection("/graphql", sdl)
                .respond("/not-json", 200, "<html>not graphql</html>")
                .respond("/data-null", 200, "{\"data\":null}");
    }

    @BeforeClass
    public void createOutputPackage() throws IOException {
        outputPath = createBallerinaPackage(Files.createTempDirectory("bal-graphql-config-output"));
    }

    @AfterClass
    public void stopServer() {
        server.close();
    }

    @AfterClass
    public void deleteOutputPackage() throws IOException {
        FileUtils.deleteDirectory(outputPath.toFile());
    }

    @Test(description = "Test validating a service generator built from a configuration file with a local schema")
    public void testValidateServiceFromConfig() throws IOException, ParseException, GenerationException {
        Path configPath = CONFIG_DIR.resolve("service-config.toml");
        // Should resolve "./schema.graphql" relative to the configuration file directory and validate successfully.
        serviceGeneration(configPath).validate();
    }

    @Test(description = "Test that the record object type generates object types as records")
    public void testGenerateServiceWithRecordObjectType() throws IOException, ParseException, GenerationException {
        Path configPath = CONFIG_DIR.resolve("schema-from-file.toml");
        Path recordOutputPath = createBallerinaPackage(Files.createTempDirectory("record-object-type"));
        GenerationContext context = createContext(configPath, recordOutputPath, ObjectType.RECORD);
        Generator generator = new ServiceGeneration(context, readConfig(configPath));
        generator.validate();
        generator.generate();
        generator.write();
        String types = Files.readString(recordOutputPath.resolve("types.bal"));
        Assert.assertTrue(types.contains("public type Book record {|"), types);
        Assert.assertFalse(types.contains("service class Book"), types);
    }

    @Test(description = "Test validating a client generator built from a configuration file with a local schema "
            + "and documents")
    public void testValidateClientFromConfig() throws IOException, ParseException, GenerationException {
        Path configPath = CONFIG_DIR.resolve("valid-client-config.toml");
        // Should resolve both the schema and the document relative to the configuration file directory.
        clientGeneration(configPath).validate();
    }

    @Test(description = "Test validating a client generator built from a configuration file without documents")
    public void testValidateClientFromConfigWithoutDocuments() throws IOException, ParseException {
        assertValidationFails(clientGeneration(CONFIG_DIR.resolve("service-config.toml")), "documents");
    }

    @Test(description = "Test validating a service generator whose schema is fetched from a url")
    public void testValidateServiceFromUrlSchema() throws IOException, ParseException, GenerationException {
        serviceGeneration(writeConfig(urlConfig("/schema.graphql"))).validate();
    }

    @Test(description = "Test validating a client generator whose schema is fetched from a url")
    public void testValidateClientFromUrlSchema() throws IOException, ParseException, GenerationException {
        clientGeneration(writeConfig(withDocuments(urlConfig("/schema.graphql")))).validate();
    }

    @Test(description = "Test that the configured headers are sent when fetching a schema from a url")
    public void testUrlSchemaSendsHeaders() throws IOException, ParseException, GenerationException {
        server.clearLastRequest();
        String config = urlConfig("/schema.graphql") + "\n[schema.headers]\nAuthorization = \"Bearer abc123\"\n";
        serviceGeneration(writeConfig(config)).validate();
        Assert.assertEquals(server.lastRequestHeader("Authorization"), "Bearer abc123");
    }

    @Test(description = "Test validating a service generator whose schema url responds with a non-200 status")
    public void testValidateServiceFromMissingUrlSchema() throws IOException, ParseException {
        assertValidationFails(serviceGeneration(writeConfig(urlConfig("/missing.graphql"))),
                "Received HTTP status 404");
    }

    @Test(description = "Test validating a service generator whose schema url responds with invalid SDL")
    public void testValidateServiceFromInvalidUrlSchema() throws IOException, ParseException {
        assertValidationFails(serviceGeneration(writeConfig(urlConfig("/bad.graphql"))),
                "GraphQL SDL validation failed");
    }

    @Test(description = "Test validating a service generator whose schema is introspected from an endpoint")
    public void testValidateServiceFromIntrospection() throws IOException, ParseException, GenerationException {
        serviceGeneration(writeConfig(introspectionConfig("/graphql"))).validate();
    }

    @Test(description = "Test validating a client generator whose schema is introspected from an endpoint")
    public void testValidateClientFromIntrospection() throws IOException, ParseException, GenerationException {
        clientGeneration(writeConfig(withDocuments(introspectionConfig("/graphql")))).validate();
    }

    @Test(description = "Test that an introspected endpoint is the default service URL of the generated client, and "
            + "that the schema headers do not add an auth config")
    public void testClientFromIntrospectionUsesEndpoint() throws IOException, ParseException, GenerationException {
        String config = withDocuments(introspectionConfig("/graphql"))
                + "\n[schema.headers]\nAuthorization = \"Bearer abc123\"\n";
        generateClient(writeConfig(config));

        String configFile = Files.readString(outputPath.resolve("config.bal"));
        Assert.assertTrue(configFile.contains("configurable string serviceUrl = \"" + server.url("/graphql") + "\";"),
                configFile);
        Assert.assertFalse(configFile.contains("token"), configFile);
        String types = Files.readString(outputPath.resolve("types.bal"));
        Assert.assertFalse(types.contains(" auth;"), types);
    }

    @Test(description = "Test that the service URL of a client generated from a schema url is set in Config.toml")
    public void testClientFromUrlSchemaHasNoServiceUrl() throws IOException, ParseException, GenerationException {
        generateClient(writeConfig(withDocuments(urlConfig("/schema.graphql"))));

        String configFile = Files.readString(outputPath.resolve("config.bal"));
        Assert.assertTrue(configFile.contains("configurable string serviceUrl = ?;"), configFile);
    }

    @Test(description = "Test that the configured headers are sent when introspecting an endpoint")
    public void testIntrospectionSendsHeaders() throws IOException, ParseException, GenerationException {
        server.clearLastRequest();
        String config = introspectionConfig("/graphql") + "\n[schema.headers]\nAuthorization = \"Bearer abc123\"\n";
        serviceGeneration(writeConfig(config)).validate();
        Assert.assertEquals(server.lastRequestHeader("Authorization"), "Bearer abc123");
    }

    @Test(description = "Test validating a service generator whose introspection endpoint does not respond with JSON")
    public void testValidateServiceFromNonJsonIntrospection() throws IOException, ParseException {
        assertValidationFails(serviceGeneration(writeConfig(introspectionConfig("/not-json"))),
                "did not return a JSON response");
    }

    @Test(description = "Test validating a service generator whose introspection endpoint responds with null data")
    public void testValidateServiceFromNullDataIntrospection() throws IOException, ParseException {
        assertValidationFails(serviceGeneration(writeConfig(introspectionConfig("/data-null"))),
                "Failed to retrieve SDL");
    }

    @Test(description = "Test that a service from a url schema is named after the package, not the url")
    public void testUrlSchemaServiceNamedAfterPackage() throws IOException, ParseException, GenerationException {
        Path packagePath = createBallerinaPackage(Files.createTempDirectory("url-service-name"));
        generateService(writeConfig(urlConfig("/schema.graphql?key=a4ewe")), packagePath);

        String types = Files.readString(packagePath.resolve("types.bal"));
        String service = Files.readString(packagePath.resolve("service.bal"));
        Assert.assertTrue(types.contains("type GraphqlTestService service object {"), types);
        Assert.assertTrue(service.contains("service GraphqlTestService on new graphql:Listener(port) {"), service);
        Assert.assertFalse(types.contains("a4ewe") || service.contains("a4ewe"), types + service);
    }

    @Test(description = "Test that a service from an introspected schema is named after the module when one is given")
    public void testIntrospectionServiceNamedAfterModule() throws IOException, ParseException, GenerationException {
        Path packagePath = createBallerinaPackage(Files.createTempDirectory("module-service-name"));
        generateService(writeConfig(introspectionConfig("/graphql")), packagePath, "orders");

        String types = Files.readString(packagePath.resolve("modules").resolve("orders").resolve("types.bal"));
        Assert.assertTrue(types.contains("type OrdersService service object {"), types);
    }

    @Test(description = "Test that a service from a url schema is named after the directory when the package has no "
            + "name")
    public void testUrlSchemaServiceNamedAfterDirectory() throws IOException, ParseException, GenerationException {
        Path packagePath = Files.createDirectories(Files.createTempDirectory("unnamed-package").resolve("my_shop"));
        Files.writeString(packagePath.resolve("Ballerina.toml"), "[package]\norg = \"test\"\nversion = \"0.1.0\"\n");
        generateService(writeConfig(urlConfig("/schema.graphql")), packagePath);

        String types = Files.readString(packagePath.resolve("types.bal"));
        Assert.assertTrue(types.contains("type MyShopService service object {"), types);
    }

    @Test(description = "Test that a given service name is used instead of the module or package name")
    public void testUrlSchemaServiceNamedAfterGivenName() throws IOException, ParseException, GenerationException {
        Path packagePath = createBallerinaPackage(Files.createTempDirectory("given-service-name"));
        generateService(writeConfig(urlConfig("/schema.graphql")), packagePath, "orders", "shop-api");

        String types = Files.readString(packagePath.resolve("modules").resolve("orders").resolve("types.bal"));
        Assert.assertTrue(types.contains("type ShopApiService service object {"), types);
    }

    @Test(description = "Test that a given service name that does not start with a letter is rejected")
    public void testInvalidGivenServiceName() throws IOException, ParseException {
        Path packagePath = createBallerinaPackage(Files.createTempDirectory("invalid-service-name"));
        Path configPath = writeConfig(urlConfig("/schema.graphql"));

        GenerationException error = Assert.expectThrows(GenerationException.class,
                () -> generateService(configPath, packagePath, null, "1shop"));
        Assert.assertTrue(error.getMessage().contains("Cannot name the service from the given name \"1shop\". "
                + "The name must start with a letter. Choose another name."), error.getMessage());
    }

    @DataProvider
    public Object[][] packageServiceNames() {
        return new Object[][]{
                {"shop", "name = \"shop.api\"", "ShopApiService"},
                {"shop", "name = \"my_shop\"", "MyShopService"},
                {"my-shop", "", "MyShopService"},
                {"123shop", "", "App123shopService"}
        };
    }

    @Test(description = "Test that a service from a url schema is named after the package name, or the directory "
            + "when the package has no name", dataProvider = "packageServiceNames")
    public void testUrlSchemaServiceNamedAfterPackageOrDirectory(String directory, String nameEntry,
                                                                 String serviceName)
            throws IOException, ParseException, GenerationException {
        Path packagePath = createPackage(directory, nameEntry);
        generateService(writeConfig(urlConfig("/schema.graphql")), packagePath);

        String types = Files.readString(packagePath.resolve("types.bal"));
        Assert.assertTrue(types.contains("type " + serviceName + " service object {"), types);
    }

    @Test(description = "Test that a package name that does not start with a letter is rejected")
    public void testInvalidPackageServiceName() throws IOException, ParseException {
        Path packagePath = createPackage("shop", "name = \"123shop\"");
        Path configPath = writeConfig(urlConfig("/schema.graphql"));

        GenerationException error = Assert.expectThrows(GenerationException.class,
                () -> generateService(configPath, packagePath));
        Assert.assertTrue(error.getMessage().contains("Cannot name the service from the package \"123shop\". "
                + "The name must start with a letter. Rename the package in Ballerina.toml, or set a name with "
                + "--service-name."), error.getMessage());
    }

    @Test(description = "Test that a service name already defined in the target module is rejected")
    public void testServiceNameDefinedInModule() throws IOException, ParseException {
        Path packagePath = createBallerinaPackage(Files.createTempDirectory("defined-service-name"));
        Path modulePath = Files.createDirectories(packagePath.resolve("modules").resolve("orders"));
        Files.writeString(modulePath.resolve("main.bal"), "public type OrdersService record {};\n");
        Path configPath = writeConfig(urlConfig("/schema.graphql"));

        GenerationException error = Assert.expectThrows(GenerationException.class,
                () -> generateService(configPath, packagePath, "orders"));
        Assert.assertTrue(error.getMessage().contains("Service name \"OrdersService\", made from the module "
                + "\"orders\", is already defined in \"main.bal\". Rename the module, or set a name with "
                + "--service-name."), error.getMessage());
        Assert.assertFalse(Files.exists(modulePath.resolve("types.bal")));
    }

    @Test(description = "Test that generating again does not clash with the service name from the previous run")
    public void testRegenerateKeepsServiceName() throws IOException, ParseException, GenerationException {
        Path packagePath = createBallerinaPackage(Files.createTempDirectory("regenerate-service-name"));
        Path configPath = writeConfig(urlConfig("/schema.graphql"));
        generateService(configPath, packagePath);

        generateService(configPath, packagePath);

        String types = Files.readString(packagePath.resolve("types.bal"));
        Assert.assertTrue(types.contains("type GraphqlTestService service object {"), types);
    }

    private static Path createPackage(String directory, String nameEntry) throws IOException {
        Path packagePath = Files.createDirectories(Files.createTempDirectory("package-name").resolve(directory));
        Files.writeString(packagePath.resolve("Ballerina.toml"),
                "[package]\norg = \"test\"\n" + nameEntry + "\nversion = \"0.1.0\"\n");
        return packagePath;
    }

    private void generateService(Path configPath, Path packagePath)
            throws IOException, ParseException, GenerationException {
        generateService(configPath, packagePath, null);
    }

    private void generateService(Path configPath, Path packagePath, String moduleName)
            throws IOException, ParseException, GenerationException {
        generateService(configPath, packagePath, moduleName, null);
    }

    private void generateService(Path configPath, Path packagePath, String moduleName, String serviceName)
            throws IOException, ParseException, GenerationException {
        GenerationContext context = GenerationContext.builder(configPath.toString())
                .withTargetOutputPath(packagePath)
                .withModuleName(moduleName)
                .withServiceName(serviceName)
                .withOverwritePrompt(NOT_INTERACTIVE)
                .withOutStream(System.out)
                .build();
        Generator generator = new ServiceGeneration(context, readConfig(configPath));
        generator.validate();
        generator.generate();
        generator.write();
    }

    private void generateClient(Path configPath) throws IOException, ParseException, GenerationException {
        Generator generator = clientGeneration(configPath);
        generator.validate();
        generator.generate();
        generator.write();
    }

    private ServiceGeneration serviceGeneration(Path configPath) throws IOException, ParseException {
        return new ServiceGeneration(createContext(configPath), readConfig(configPath));
    }

    private ClientGeneration clientGeneration(Path configPath) throws IOException, ParseException {
        return new ClientGeneration(createContext(configPath), readConfig(configPath));
    }

    private GenerationContext createContext(Path configPath) {
        return createContext(configPath, outputPath, null);
    }

    private GenerationContext createContext(Path configPath, Path targetOutputPath, ObjectType declaredObjectType) {
        return GenerationContext.builder(configPath.toString())
                .withTargetOutputPath(targetOutputPath)
                .withDeclaredObjectType(declaredObjectType)
                .withOverwritePrompt(NOT_INTERACTIVE)
                .withOutStream(System.out)
                .build();
    }

    private BalGraphqlConfig readConfig(Path configPath) throws IOException, ParseException {
        return BalGraphqlConfigReader.read(configPath, System.out);
    }

    private static void assertValidationFails(Generator generator, String expectedMessage) {
        try {
            generator.validate();
            Assert.fail("Expected a GenerationException containing \"" + expectedMessage + "\"");
        } catch (GenerationException e) {
            Assert.assertTrue(e.getMessage().contains(expectedMessage), "Unexpected message: " + e.getMessage());
        }
    }

    private String urlConfig(String path) {
        return "[schema]\nsource = \"url\"\nurl = \"" + server.url(path) + "\"\n";
    }

    private String introspectionConfig(String path) {
        return "[schema]\nsource = \"introspection\"\nendpoint = \"" + server.url(path) + "\"\n";
    }

    private static String withDocuments(String config) {
        // A TOML literal string, so a Windows path's backslashes are kept as-is.
        return "documents = ['" + CONFIG_DIR.resolve("query.graphql") + "']\n\n" + config;
    }

    private static Path writeConfig(String content) throws IOException {
        Path configPath = Files.createTempDirectory("bal-graphql-config").resolve(BalGraphqlConfig.FILE_NAME);
        Files.writeString(configPath, content);
        return configPath;
    }
}
