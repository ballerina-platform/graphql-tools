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

package io.ballerina.graphql.cmd;

import io.ballerina.cli.launcher.BLauncherException;
import io.ballerina.graphql.cmd.config.BalGraphqlConfig;
import io.ballerina.graphql.cmd.generator.OverwritePrompt;
import io.ballerina.graphql.common.GraphqlTest;
import org.apache.commons.io.FileUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import picocli.CommandLine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static io.ballerina.graphql.cmd.Constants.MESSAGE_FOR_EMPTY_CONFIGURATION_FILE;
import static io.ballerina.graphql.cmd.Constants.MESSAGE_FOR_INVALID_CONFIGURATION_FILE_CONTENT;
import static io.ballerina.graphql.cmd.Constants.MESSAGE_FOR_INVALID_FILE_EXTENSION;
import static io.ballerina.graphql.cmd.Constants.MESSAGE_FOR_INVALID_MODE;
import static io.ballerina.graphql.cmd.Constants.MESSAGE_MISSING_SCHEMA_FILE;
import static io.ballerina.graphql.common.ServiceGenResources.expectedFile;
import static io.ballerina.graphql.common.ServiceGenResources.missingCharConfig;
import static io.ballerina.graphql.common.ServiceGenResources.missingSchemaConfig;
import static io.ballerina.graphql.common.ServiceGenResources.singleObjectConfig;
import static io.ballerina.graphql.common.ServiceGenResources.singleObjectSchemaFile;
import static io.ballerina.graphql.common.ServiceGenResources.validConfig;
import static io.ballerina.graphql.common.ServiceGenResources.validSchemaFile;
import static io.ballerina.graphql.common.TestUtils.createBallerinaPackage;

/**
 * This class is used to test the functionality of the GraphQL command.
 */
public class GraphqlCmdTest extends GraphqlTest {
    private static final String SINGLE_OBJECT_CONFIG = singleObjectConfig().toString();
    private static final String NAMELESS_SCHEMA_CONFIG = """
            [schema]
            source = "file"
            path = ".graphql"
            """;

    private static final String SUCCESS_MESSAGE =
            "The service generation process is complete. The following files were written.";
    private static final String CREATED_FILE_PREFIX = "-- ";
    private static final Log log = LogFactory.getLog(GraphqlCmdTest.class);

    @AfterMethod
    public void afterTestCase() {
        File directory = new File(this.tmpDir.toString());
        if (directory.isDirectory()) {
            File[] files = directory.listFiles();
            Assert.assertNotNull(files);
            for (File file : files) {
                if (file.isFile()) {
                    file.delete();
                }
            }
        }
    }

    @Test(description = "Test successful graphql command execution")
    public void testExecute() {
        Path graphqlConfigYaml = resourceDir.resolve(Paths.get("specs", "graphql.config.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            for (String fileName : List.of("client.bal", "documents.bal", "types.bal", "config.bal")) {
                Assert.assertEquals(readContentWithFormat(this.tmpDir.resolve(fileName)),
                        readContentWithFormat(resourceDir.resolve(Paths.get("expectedGenCode", fileName))), fileName);
            }
            List<String> lines = output.lines().toList();
            int messageLine = lines.indexOf(
                    "The client generation process is complete. The following files were written.");
            Assert.assertNotEquals(messageLine, -1, output);
            Assert.assertTrue(lines.get(messageLine + 1).startsWith("-- ")
                    && lines.get(messageLine + 1).endsWith("client.bal"), output);
            Assert.assertTrue(lines.get(messageLine + 2).endsWith("documents.bal"), output);
            Assert.assertTrue(lines.get(messageLine + 3).endsWith("types.bal"), output);
            Assert.assertTrue(lines.get(messageLine + 4).endsWith("config.bal"), output);
            Assert.assertEquals(exitCaptor.getExitCode(), 0, "Successful execution should exit with code 0");
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test graphql command execution with mode flag")
    public void testExecuteWithModeFlag() {
        Path config = singleObjectConfig();
        String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--mode", "service"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            Assert.assertTrue(Files.exists(this.tmpDir.resolve("service.bal")));
            Assert.assertTrue(Files.exists(this.tmpDir.resolve("types.bal")));
            String generatedServiceContent = readContent(this.tmpDir.resolve("service.bal"));
            String generatedTypesContent = readContent(this.tmpDir.resolve("types.bal"));

            String expectedServiceContent = readContent(expectedFile("serviceForSchemaWithSingleObject.bal"));
            String expectedTypesContent = readContent(expectedFile("typesWithSingleObjectDefault.bal"));
            Assert.assertEquals(generatedServiceContent, expectedServiceContent);
            Assert.assertEquals(generatedTypesContent, expectedTypesContent);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that a service is generated from a configuration file without the mode flag")
    public void testExecutionWithoutModeFlagForConfigInput() {
        String[] args = {SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString()};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            Assert.assertTrue(Files.exists(this.tmpDir.resolve("service.bal")));
            Assert.assertTrue(Files.exists(this.tmpDir.resolve("types.bal")));
            String generatedServiceContent = readContent(this.tmpDir.resolve("service.bal"));
            String generatedTypesContent = readContent(this.tmpDir.resolve("types.bal"));

            String expectedServiceContent = readContent(expectedFile("serviceForSchemaWithSingleObject.bal"));
            String expectedTypesContent = readContent(expectedFile("typesWithSingleObjectDefault.bal"));
            Assert.assertEquals(generatedServiceContent, expectedServiceContent);
            Assert.assertEquals(generatedTypesContent, expectedTypesContent);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test graphql command execution with mode and the record object type")
    public void testExecutionWithModeAndRecordObjectType() {
        Path config = validConfig("SchemaWithObjectTakingInputArgumentApi");
        String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--mode", "service",
                "--object-type", "record"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();

            Assert.assertTrue(Files.exists(this.tmpDir.resolve("service.bal")));
            Assert.assertTrue(Files.exists(this.tmpDir.resolve("types.bal")));
            String generatedServiceContent = readContent(this.tmpDir.resolve("service.bal"));
            String generatedTypesContent = readContent(this.tmpDir.resolve("types.bal"));

            String expectedServiceContent =
                    readContent(expectedFile("serviceForSchemaWithObjectTakingInputArgument.bal"));
            String expectedTypesContent =
                    readContent(expectedFile("typesWithObjectTakingInputArgumentRecordsAllowed.bal"));
            Assert.assertEquals(generatedServiceContent, expectedServiceContent);
            Assert.assertEquals(generatedTypesContent, expectedTypesContent);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that service generation lists the files it created")
    public void testExecutePrintsCreatedFiles() {
        Path config = singleObjectConfig();
        Path outputPath = this.tmpDir.resolve("created-files-output");
        String[] args = {config.toString(), "-o", outputPath.toString(), "--mode", "service"};
        try {
            createBallerinaPackage(outputPath);
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(SUCCESS_MESSAGE), output);
            List<String> createdFiles = createdFiles(output);
            Assert.assertEquals(createdFiles.size(), 2, output);
            Assert.assertTrue(createdFiles.get(0).endsWith("types.bal"), output);
            Assert.assertTrue(createdFiles.get(1).endsWith("service.bal"), output);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that a schema file name that cannot be made an identifier is reported clearly")
    public void testExecuteWithInvalidServiceName() throws IOException {
        Path validSchema = singleObjectSchemaFile();
        // A file named ".graphql" has an empty name, which cannot be used as the service name. The schema is created
        // by the test, so its configuration is written next to it.
        Path schemaDirectory = Files.createDirectories(this.tmpDir.resolve("nameless-schema"));
        try {
            Files.copy(validSchema, schemaDirectory.resolve(".graphql"));
            Path config = Files.writeString(schemaDirectory.resolve(BalGraphqlConfig.FILE_NAME),
                    NAMELESS_SCHEMA_CONFIG);
            String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--mode", "service"};
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("GraphQL service types file generation failed: "
                    + "Cannot name the service from the schema file \"\". The name must start with a letter. "
                    + "Rename the schema file, or set a name with --service-name."),
                    output);
            Assert.assertFalse(Files.exists(this.tmpDir.resolve("types.bal")), output);
        } catch (BLauncherException e) {
            Assert.fail(e.getMessage());
        } finally {
            // Removed here, since the per-test cleanup only deletes the files directly in the output directory.
            FileUtils.deleteDirectory(schemaDirectory.toFile());
        }
    }

    @Test(description = "Test that existing output files are not overwritten when the run cannot ask")
    public void testExistingFileRefusedWhenNotInteractive() throws IOException {
        Path typesFile = Files.writeString(this.tmpDir.resolve("types.bal"), "// existing");
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, question -> Optional.empty(),
                SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service");

        Assert.assertEquals(exitCaptor.getExitCode(), 4, output);
        Assert.assertTrue(output.contains("The following file(s) already exist." + System.lineSeparator()
                + "  " + displayPath(typesFile)), output);
        Assert.assertTrue(output.contains("Cannot ask to overwrite these file(s) in a non-interactive run. "
                + "Use --force to overwrite them."), output);
        Assert.assertEquals(Files.readString(typesFile), "// existing");
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("service.bal")), output);
    }

    @DataProvider(name = "overwriteAnswers")
    public Object[][] overwriteAnswers() {
        return new Object[][]{{"y", true}, {"Y", true}, {"yes", true}, {" y ", true}, {"n", false}, {"no", false},
                {"", false}, {"x", false}};
    }

    @Test(description = "Test that existing output files are overwritten only when the user agrees",
            dataProvider = "overwriteAnswers")
    public void testOverwritePromptAnswer(String answer, boolean overwritten) throws IOException {
        Path typesFile = Files.writeString(this.tmpDir.resolve("types.bal"), "// existing");
        List<String> questions = new ArrayList<>();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, question -> {
            questions.add(question);
            return Optional.of(answer);
        }, SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service");

        Assert.assertEquals(questions, List.of("Overwrite these file(s)? [y/N] "), output);
        if (overwritten) {
            Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
            Assert.assertEquals(readContent(typesFile), readContent(expectedFile("typesWithSingleObjectDefault.bal")));
            Assert.assertTrue(Files.exists(this.tmpDir.resolve("service.bal")), output);
        } else {
            Assert.assertEquals(exitCaptor.getExitCode(), 4, output);
            Assert.assertTrue(output.contains("No files were written."), output);
            Assert.assertEquals(Files.readString(typesFile), "// existing");
            Assert.assertFalse(Files.exists(this.tmpDir.resolve("service.bal")), output);
        }
    }

    @Test(description = "Test that no output file is written yet when the user is asked")
    public void testNothingWrittenWhenAsked() throws IOException {
        Path typesFile = Files.writeString(this.tmpDir.resolve("types.bal"), "// existing");
        Path serviceFile = this.tmpDir.resolve("service.bal");
        List<String> typesWhenAsked = new ArrayList<>();
        List<Boolean> serviceExistsWhenAsked = new ArrayList<>();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, question -> {
            try {
                typesWhenAsked.add(Files.readString(typesFile));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            serviceExistsWhenAsked.add(Files.exists(serviceFile));
            return Optional.of("y");
        }, SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service");

        Assert.assertEquals(typesWhenAsked, List.of("// existing"), output);
        Assert.assertEquals(serviceExistsWhenAsked, List.of(false), output);
        Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
        Assert.assertTrue(Files.exists(serviceFile), output);
    }

    @Test(description = "Test that an invalid schema fails without asking and leaves existing files untouched")
    public void testInvalidSchemaFailsBeforeAsking() throws IOException {
        Path typesFile = Files.writeString(this.tmpDir.resolve("types.bal"), "// existing");
        String config = missingCharConfig().toString();
        List<String> questions = new ArrayList<>();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, recordingPrompt(questions),
                config, "-o", this.tmpDir.toString(), "--mode", "service");

        Assert.assertEquals(exitCaptor.getExitCode(), 1, output);
        Assert.assertTrue(output.contains("GraphQL SDL validation failed."), output);
        Assert.assertTrue(questions.isEmpty(), output);
        Assert.assertFalse(output.contains("already exist"), output);
        Assert.assertEquals(Files.readString(typesFile), "// existing");
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("service.bal")), output);
    }

    @Test(description = "Test that the user is not asked when no output file exists")
    public void testNoPromptWithoutExistingFiles() throws IOException {
        List<String> questions = new ArrayList<>();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, recordingPrompt(questions),
                SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service");

        Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
        Assert.assertTrue(questions.isEmpty(), output);
        Assert.assertFalse(output.contains("already exist"), output);
    }

    @Test(description = "Test that an existing output file is overwritten with the force flag without asking")
    public void testExecuteOverwritesExistingFileWithForce() throws IOException {
        Path typesFile = Files.writeString(this.tmpDir.resolve("types.bal"), "// existing");
        List<String> questions = new ArrayList<>();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, recordingPrompt(questions),
                SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service", "--force");

        Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
        Assert.assertTrue(questions.isEmpty(), output);
        Assert.assertFalse(output.contains("already exist"), output);
        Assert.assertEquals(readContent(typesFile), readContent(expectedFile("typesWithSingleObjectDefault.bal")));
    }

    @Test(description = "Test that a destination that is not writable fails before the prompt, also in a dry run")
    public void testNotWritableDirectoryRejected() throws IOException {
        Path packageRoot = createBallerinaPackage(this.tmpDir.resolve("not-writable"));
        Path moduleRoot = Files.createDirectories(packageRoot.resolve("modules").resolve("books"));
        File moduleDirectory = moduleRoot.toFile();
        try {
            if (!moduleDirectory.setWritable(false) || Files.isWritable(moduleRoot)) {
                throw new SkipException("Cannot make a directory read-only on this system");
            }
            for (String[] extraArgs : new String[][]{{}, {"--dry-run"}}) {
                List<String> questions = new ArrayList<>();
                ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
                List<String> args = new ArrayList<>(List.of(SINGLE_OBJECT_CONFIG, "-o", packageRoot.toString(),
                        "--mode", "service", "--module", "books"));
                args.addAll(List.of(extraArgs));

                String output = run(exitCaptor, recordingPrompt(questions), args.toArray(String[]::new));

                Assert.assertEquals(exitCaptor.getExitCode(), 1, output);
                Assert.assertTrue(output.contains("Cannot write to \"" + displayPath(moduleRoot)
                        + "\". Check its permissions."), output);
                Assert.assertTrue(questions.isEmpty(), output);
                Assert.assertFalse(output.contains("Dry run:"), output);
            }
        } finally {
            moduleDirectory.setWritable(true);
            FileUtils.deleteDirectory(packageRoot.toFile());
        }
    }

    @Test(description = "Test that a file in place of a needed directory fails before the prompt")
    public void testFileInPlaceOfDirectoryRejected() throws IOException {
        Path packageRoot = createBallerinaPackage(this.tmpDir.resolve("file-in-place"));
        Path modulesFile = Files.writeString(packageRoot.resolve("modules"), "");
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

            String output = run(exitCaptor, recordingPrompt(new ArrayList<>()),
                    SINGLE_OBJECT_CONFIG, "-o", packageRoot.toString(), "--mode", "service", "--module", "books");

            Assert.assertEquals(exitCaptor.getExitCode(), 1, output);
            Assert.assertTrue(output.contains("\"" + displayPath(modulesFile) + "\" is not a directory."), output);
        } finally {
            FileUtils.deleteDirectory(packageRoot.toFile());
        }
    }

    @Test(description = "Test that a directory in place of an output file fails before the prompt, also in a dry run")
    public void testDirectoryInPlaceOfFileRejected() throws IOException {
        Path packageRoot = createBallerinaPackage(this.tmpDir.resolve("directory-in-place"));
        Path serviceDirectory = Files.createDirectories(packageRoot.resolve("service.bal"));
        try {
            for (String[] extraArgs : new String[][]{{}, {"--dry-run"}}) {
                List<String> questions = new ArrayList<>();
                ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
                List<String> args = new ArrayList<>(List.of(SINGLE_OBJECT_CONFIG, "-o", packageRoot.toString(),
                        "--mode", "service"));
                args.addAll(List.of(extraArgs));

                String output = run(exitCaptor, recordingPrompt(questions), args.toArray(String[]::new));

                Assert.assertEquals(exitCaptor.getExitCode(), 1, output);
                Assert.assertTrue(output.contains("Cannot write to \"" + displayPath(serviceDirectory)
                        + "\": it is a directory."), output);
                Assert.assertTrue(questions.isEmpty(), output);
                Assert.assertFalse(output.contains("Dry run:"), output);
                Assert.assertTrue(Files.isDirectory(serviceDirectory), output);
            }
        } finally {
            FileUtils.deleteDirectory(packageRoot.toFile());
        }
    }

    @Test(description = "Test that a dry run lists the module it would create, but not one that already exists")
    public void testDryRunReportsModuleToCreate() throws IOException {
        Path packageRoot = createBallerinaPackage(this.tmpDir.resolve("module-to-create"));
        Path moduleRoot = packageRoot.resolve("modules").resolve("books");
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, recordingPrompt(new ArrayList<>()), SINGLE_OBJECT_CONFIG,
                    "-o", packageRoot.toString(), "--mode", "service", "--module", "books", "--dry-run");

            Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
            Assert.assertTrue(output.contains("  create     " + displayPath(moduleRoot) + " (module)"), output);
            Assert.assertTrue(output.contains("2 to create, 0 to overwrite."), output);
            Assert.assertFalse(Files.exists(moduleRoot), output);

            Files.createDirectories(moduleRoot);
            exitCaptor = new ExitCodeCaptor();
            output = run(exitCaptor, recordingPrompt(new ArrayList<>()), SINGLE_OBJECT_CONFIG,
                    "-o", packageRoot.toString(), "--mode", "service", "--module", "books", "--dry-run");

            Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
            Assert.assertFalse(output.contains("(module)"), output);
        } finally {
            FileUtils.deleteDirectory(packageRoot.toFile());
        }
    }

    @DataProvider(name = "dryRunFlags")
    public Object[][] dryRunFlags() {
        return new Object[][]{{"--dry-run"}, {"-n"}};
    }

    @Test(description = "Test that a dry run lists the files it would create without writing them",
            dataProvider = "dryRunFlags")
    public void testDryRunListsFilesWithoutWriting(String dryRunFlag) {
        Path config = singleObjectConfig();
        Path outputPath = this.tmpDir.resolve("dry-run-output");
        String[] args = {config.toString(), "-o", outputPath.toString(), "--mode", "service", dryRunFlag};
        try {
            createBallerinaPackage(outputPath);
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("Dry run: no files were written."));
            Assert.assertTrue(output.contains("2 to create, 0 to overwrite."));
            Assert.assertFalse(output.contains(SUCCESS_MESSAGE), output);
            Assert.assertFalse(Files.exists(outputPath.resolve("types.bal")));
            Assert.assertFalse(Files.exists(outputPath.resolve("service.bal")));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that a dry run reports an existing file as overwritten without asking")
    public void testDryRunReportsExistingFileAsOverwritten() throws IOException {
        Path typesFile = Files.writeString(this.tmpDir.resolve("types.bal"), "// existing");
        List<String> questions = new ArrayList<>();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, recordingPrompt(questions),
                SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service", "--dry-run");

        Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
        Assert.assertTrue(questions.isEmpty(), output);
        Assert.assertTrue(output.contains("1 to create, 1 to overwrite."), output);
        Assert.assertTrue(output.contains("overwrite  " + displayPath(typesFile)), output);
        Assert.assertEquals(Files.readString(typesFile), "// existing");
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("service.bal")));
    }

    @Test(description = "Test that a dry run with the force flag reports an existing file as overwritten")
    public void testDryRunWithForceReportsOverwrite() {
        Path config = singleObjectConfig();
        String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--mode", "service", "--dry-run", "--force"};
        try {
            Path typesFile = this.tmpDir.resolve("types.bal");
            Files.writeString(typesFile, "// existing");
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("1 to create, 1 to overwrite."));
            Assert.assertEquals(Files.readString(typesFile), "// existing");
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that a dry run with an invalid schema shows the error and no report")
    public void testDryRunWithInvalidSchema() {
        Path config = missingCharConfig();
        String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--mode", "service", "--dry-run"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("GraphQL SDL validation failed."));
            Assert.assertFalse(output.contains("Dry run:"));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that the removed -i flag is rejected")
    public void testExecuteWithRemovedInputFlag() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, "-i", BalGraphqlConfig.FILE_NAME);
        Assert.assertTrue(output.contains(
                "Unknown option \"-i\". Run \"bal graphql --help\" to see the available options."), output);
        assertUsageError(output, exitCaptor);
    }

    @Test(description = "Test graphql command execution with more than one input argument")
    public void testExecuteWithMultipleInputArguments() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, BalGraphqlConfig.FILE_NAME, "extra.toml");
        Assert.assertTrue(output.contains("Only one input file can be given. Found: balGraphQL.toml, extra.toml."),
                output);
        assertUsageError(output, exitCaptor);
    }

    @Test(description = "Test graphql command execution with invalid mode argument")
    public void testExecuteWithInvalidModeArgument() {
        Path config = singleObjectConfig();
        String mode = "invalid-service";
        String[] args = {config.toString(), "--mode", mode, "--object-type", "record"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            String message = String.format(MESSAGE_FOR_INVALID_MODE, mode);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(message));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test graphql command execution with invalid config file extension")
    public void testExecuteWithInvalidConfigFileExtension() {
        Path graphqlConfigYaml = this.tmpDir.resolve("graphql.config.yam");
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        String message = String.format(MESSAGE_FOR_INVALID_FILE_EXTENSION, graphqlConfigYaml);
        try {
            Files.writeString(graphqlConfigYaml, "");
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(message), output);
            assertInvalidTarget(output, exitCaptor);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @DataProvider(name = "invalidFileNameExtension")
    public Object[] createInvalidFileNameExtensionData() {
        return new Object[]{"graphql.config.yam", "service.bl", "schema.grq", "schema.py"};
    }

    @Test(description = "Test graphql command execution with invalid file extensions",
            dataProvider = "invalidFileNameExtension")
    public void testExecuteWithInvalidFileExtensions(String invalidFileNameExtension) {
        Path filePath = this.tmpDir.resolve(invalidFileNameExtension);
        String[] args = {filePath.toString(), "-o", this.tmpDir.toString()};
        try {
            Files.writeString(filePath, "");
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            String message = String.format(MESSAGE_FOR_INVALID_FILE_EXTENSION, filePath);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(message), output);
            assertInvalidTarget(output, exitCaptor);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that quotes and braces in the input path are printed as they are in the input errors")
    public void testInputErrorsWithFormatCharacters() throws IOException {
        Path missing = this.tmpDir.resolve("shop{1}");
        ExitCodeCaptor missingCaptor = new ExitCodeCaptor();
        String missingOutput = run(missingCaptor, missing.toString());
        Assert.assertTrue(missingOutput.contains(String.format("\"%s\" does not exist.", missing)), missingOutput);
        assertInvalidTarget(missingOutput, missingCaptor);

        Path unsupported = Files.writeString(this.tmpDir.resolve("it's {a}.txt"), "");
        ExitCodeCaptor unsupportedCaptor = new ExitCodeCaptor();
        String unsupportedOutput = run(unsupportedCaptor, unsupported.toString());
        Assert.assertTrue(unsupportedOutput.contains(String.format(MESSAGE_FOR_INVALID_FILE_EXTENSION, unsupported)),
                unsupportedOutput);
        assertInvalidTarget(unsupportedOutput, unsupportedCaptor);

        Path schema = this.tmpDir.resolve("o'brien{}.graphql");
        ExitCodeCaptor schemaCaptor = new ExitCodeCaptor();
        String schemaOutput = run(schemaCaptor, schema.toString());
        Assert.assertTrue(schemaOutput.contains(String.format("File \"%s\" is a GraphQL schema", schema)),
                schemaOutput);
        assertUsageError(schemaOutput, schemaCaptor);
    }

    @DataProvider(name = "schemaFileInputFlags")
    public Object[][] createSchemaFileInputFlagsData() {
        return new Object[][]{
                {new String[]{}},
                {new String[]{"--mode", "service"}},
                {new String[]{"--object-type", "record"}},
                {new String[]{"--service-name", "users"}},
                {new String[]{"--merge"}},
                {new String[]{"--dry-run"}}
        };
    }

    @Test(description = "Test that a GraphQL schema file is rejected as input, with any flag",
            dataProvider = "schemaFileInputFlags")
    public void testExecuteWithSchemaFileInput(String[] flags) throws IOException {
        String schema = singleObjectSchemaFile().toString();
        List<String> args = new ArrayList<>(List.of(schema, "-o", this.tmpDir.toString()));
        args.addAll(List.of(flags));
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, args.toArray(new String[0]));
        Assert.assertTrue(output.contains("File \"" + schema + "\" is a GraphQL schema and cannot be used as input. "
                + "Set it as the [schema] path in a balGraphQL.toml file and pass that file instead."), output);
        assertUsageError(output, exitCaptor);
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("service.bal")), output);
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("types.bal")), output);
    }

    @DataProvider(name = "mismatchModeAndFile")
    public Object[][] createMismatchModeAndFileData() {
        return new Object[][]{{"service", "graphql.config.yaml"}, {"client", "service.bal"}};
    }

    @Test(description = "Test that schema is no longer accepted as a mode")
    public void testExecuteWithSchemaMode() {
        Path filePath = resourceDir.resolve(Paths.get("specs", "service.bal"));
        String[] args = {filePath.toString(), "-o", this.tmpDir.toString(), "--mode", "schema"};
        try {
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, new ExitCodeCaptor());
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(String.format(MESSAGE_FOR_INVALID_MODE, "schema")));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(
            description = "Test graphql command execution with mismatch mode and file extension",
            dataProvider = "mismatchModeAndFile"
    )
    public void testExecuteWithMismatchModeAndFileExtension(String mode, String fileName) {
        Path filePath = resourceDir.resolve(Paths.get("specs", fileName));
        String[] args = {filePath.toString(), "-o", this.tmpDir.toString(), "--mode", mode};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            String message = String.format(Constants.MESSAGE_FOR_MISMATCH_MODE_AND_FILE_EXTENSION, mode, filePath);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(message));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @DataProvider(name = "objectTypeWithNonServiceInput")
    public Object[][] createObjectTypeWithNonServiceInputData() {
        return new Object[][]{{"graphql.config.yaml"}, {"service.bal"}};
    }

    @Test(
            description = "Test graphql command execution with an object type for an input that is not a service",
            dataProvider = "objectTypeWithNonServiceInput"
    )
    public void testExecuteWithObjectTypeForNonServiceInput(String fileName) {
        Path filePath = resourceDir.resolve(Paths.get("specs", fileName));
        String[] args = new String[]{filePath.toString(), "-o", this.tmpDir.toString(), "--object-type", "record"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("only applies to service generation"), "Unexpected output: " + output);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that a service name is rejected for an input that is not a service",
            dataProvider = "objectTypeWithNonServiceInput")
    public void testExecuteWithServiceNameForNonServiceInput(String fileName) throws IOException {
        Path filePath = resourceDir.resolve(Paths.get("specs", fileName));
        String[] args = {filePath.toString(), "-o", this.tmpDir.toString(), "--service-name", "orders"};
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, new ExitCodeCaptor());
        new CommandLine(graphqlCmd).parseArgs(args);
        graphqlCmd.execute();
        String output = readOutput(true);
        Assert.assertTrue(output.contains(String.format("The --service-name flag only applies to service generation. "
                + "It cannot be used with \"%s\".", filePath)), output);
    }

    @Test(description = "Test graphql command execution with an unsupported object type value")
    public void testExecuteWithInvalidObjectType() {
        Path config = singleObjectConfig();
        String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--object-type", "banana"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("\"banana\" is not a supported value for --object-type"),
                    "Unexpected output: " + output);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that the removed -r flag is rejected")
    public void testExecuteWithRemovedRecordsFlag() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, BalGraphqlConfig.FILE_NAME, "-r");
        Assert.assertTrue(output.contains(
                "Unknown option \"-r\". Run \"bal graphql --help\" to see the available options."), output);
        assertUsageError(output, exitCaptor);
    }

    @Test(description = "Test that option values can be given after an equals sign")
    public void testExecuteWithEqualsSeparatedValues() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "--output=" + this.tmpDir, "--mode=service",
                "--object-type=service", "--service-name=orders");

        String types = Files.readString(this.tmpDir.resolve("types.bal"));
        Assert.assertTrue(types.contains("type OrdersService service object {"), output + types);
    }

    @DataProvider
    public Object[][] removedShortFlags() {
        return new Object[][]{{"-f"}, {"-d"}, {"-s"}};
    }

    @Test(description = "Test that the removed short flags are rejected", dataProvider = "removedShortFlags")
    public void testExecuteWithRemovedShortFlag(String flag) throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, BalGraphqlConfig.FILE_NAME, flag);
        Assert.assertTrue(output.contains(String.format(
                "Unknown option \"%s\". Run \"bal graphql --help\" to see the available options.", flag)), output);
        assertUsageError(output, exitCaptor);
    }

    @Test(description = "Test graphql command execution with invalid schema file path")
    public void testExecuteWithInvalidSchemaFilePath() {
        Path config = missingSchemaConfig();
        Path missingSchema = validSchemaFile("missing");
        String[] args = {config.toString(), "-o", this.tmpDir.toString(), "--mode", "service"};
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
            new CommandLine(graphqlCmd).parseArgs(args);
            String message = String.format(MESSAGE_MISSING_SCHEMA_FILE, missingSchema);
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(message));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test graphql command execution with empty config file")
    public void testExecuteWithEmptyConfigFile() {
        Path graphqlConfigYaml = resourceDir.resolve(Paths.get("specs", "empty.graphql.config.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(MESSAGE_FOR_EMPTY_CONFIGURATION_FILE));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test graphql command execution with invalid config file content")
    public void testExecuteWithInvalidConfigFileContent() {
        Path graphqlConfigYaml = resourceDir.resolve(Paths.get("specs", "invalid.graphql.config.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains(MESSAGE_FOR_INVALID_CONFIGURATION_FILE_CONTENT));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test successful graphql command execution with projects in config file")
    public void testExecuteWithProjects() {
        Path graphqlConfigYaml = resourceDir.resolve(Paths.get("specs", "graphql-config-with-projects.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();

            Path countryModulePath = this.tmpDir.resolve("modules").resolve("country");
            Assert.assertTrue(Files.exists(countryModulePath));
            Assert.assertTrue(Files.isDirectory(countryModulePath));
            Assert.assertTrue(Files.exists(countryModulePath.resolve("client.bal")));
            String generatedClientContent = readContent(countryModulePath.resolve("client.bal"));
            Assert.assertTrue(Files.exists(countryModulePath.resolve("types.bal")));
            String generatedTypesContent = readContent(countryModulePath.resolve("types.bal"));

            Path expectedClientFile = resourceDir.resolve(Paths.get("expectedGenCode", "client.bal"));
            Path expectedTypesFile = resourceDir.resolve(Paths.get("expectedGenCode", "types.bal"));
            String expectedClientContent = readContent(expectedClientFile);
            String expectedTypesContent = readContent(expectedTypesFile);
            Assert.assertEquals(generatedClientContent, expectedClientContent);
            Assert.assertEquals(generatedTypesContent, expectedTypesContent);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test successful graphql command execution with schema URL in config file", enabled = false)
    public void testExecuteWithSchemaUrl() {
        Path graphqlConfigYaml = resourceDir.resolve(Paths.get("specs", "graphql-config-with-schema-url.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            Path expectedClientFile = resourceDir.resolve(Paths.get("expectedGenCode", "client.bal"));
            Path expectedTypesFile = resourceDir.resolve(Paths.get("expectedGenCode", "types.bal"));
            String expectedClientContent = readContent(expectedClientFile);
            String expectedTypesContent = readContent(expectedTypesFile);
            if (Files.exists(this.tmpDir.resolve("client.bal")) && Files.exists(this.tmpDir.resolve("types.bal"))) {
                String generatedClientContent = readContent(this.tmpDir.resolve("client.bal"));
                String generatedTypesContent = readContent(this.tmpDir.resolve("types.bal"));
                Assert.assertEquals(generatedClientContent, expectedClientContent);
                Assert.assertEquals(generatedTypesContent, expectedTypesContent);
            } else {
                Assert.fail("Code generation failed. : " + readOutput(true));
            }
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test successful graphql command execution with invalid introspection URL in config file")
    public void testExecuteWithInvalidIntrospectionUrl() {
        Path graphqlConfigYaml =
                resourceDir.resolve(Paths.get("specs", "graphql-config-with-invalid-introspection-url.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("Failed to retrieve SDL."));
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test generating a client for a mutation that returns a scalar")
    public void testExecuteWithScalarMutation() {
        Path graphqlConfigYaml =
                resourceDir.resolve(Paths.get("specs", "graphql-schema-with-unsupported-operations.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
            String client = readContentWithFormat(this.tmpDir.resolve("client.bal"));
            Assert.assertTrue(client.contains(
                    "remote isolated function MyMutation() returns MyMutationResponse|graphql:ClientError {"),
                    client);
            String types = readContentWithFormat(this.tmpDir.resolve("types.bal"));
            Assert.assertTrue(types.contains("string updateName;"), types);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test the error message for a subscription, which is not supported yet")
    public void testExecuteWithSubscription() {
        Path graphqlConfigYaml =
                resourceDir.resolve(Paths.get("specs", "graphql-schema-with-subscription.yaml"));
        String[] args = {graphqlConfigYaml.toString(), "-o", this.tmpDir.toString()};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("Subscription \"MySub\" is not supported yet."), output);
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @DataProvider(name = "invalidDocuments")
    public Object[][] invalidDocuments() {
        return new Object[][]{
                {"", "is empty."},
                {"query broken { countries { name }", "has invalid syntax at line 1, column 34."}
        };
    }

    @Test(description = "Test that an empty or invalid document gives an error instead of a stack trace",
            dataProvider = "invalidDocuments")
    public void testExecuteWithInvalidDocument(String content, String expectedError) throws IOException {
        Path document = this.tmpDir.resolve("ops.graphql");
        Files.writeString(document, content);
        Path config = this.tmpDir.resolve(BalGraphqlConfig.FILE_NAME);
        Files.writeString(config, "documents = ['" + document + "']\n\n[schema]\nsource = \"file\"\npath = '"
                + resourceDir.resolve(Paths.get("specs", "schema.graphql")) + "'\n");
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();

        String output = run(exitCaptor, config.toString(), "-o", this.tmpDir.toString());

        Assert.assertTrue(output.contains("GraphQL document \"" + document + "\" " + expectedError), output);
        Assert.assertFalse(output.contains("Exception"), output);
        Assert.assertEquals(exitCaptor.getExitCode(), 1, output);
    }

    @Test(description = "Test that no input gives a usage error with the synopsis instead of the full help")
    public void testExecuteWithNoArgs() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor);
        Assert.assertTrue(output.contains("Missing required argument <input>."), output);
        assertUsageError(output, exitCaptor);
        Assert.assertFalse(output.contains("SYNOPSIS"), output);
        Assert.assertFalse(output.contains("DESCRIPTION"), output);
        Assert.assertFalse(output.contains("--object-type"), output);
    }

    @Test(description = "Test that an error that is not a usage error does not point to the help")
    public void testRuntimeErrorWithoutUsage() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, missingSchemaConfig().toString(),
                "-o", this.tmpDir.toString(), "--mode", "service");
        Assert.assertEquals(exitCaptor.getExitCode(), 1, output);
        Assert.assertFalse(output.contains("Usage: bal graphql"), output);
        Assert.assertFalse(output.contains("Try 'bal graphql --help'"), output);
    }

    @Test(description = "Test graphql command with help flag")
    public void testExecuteWithHelpFlag() {
        String[] args = {"-h"};
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        try {
            graphqlCmd.execute();
            String output = readOutput(true);
            Assert.assertTrue(output.contains("SYNOPSIS"));
            Assert.assertTrue(output.contains("--force"), output);
            Assert.assertFalse(output.contains("-f, --force"), output);
            Assert.assertTrue(output.contains("-n, --dry-run"), output);
            Assert.assertFalse(output.contains("-s, --service"), output);
            Assert.assertTrue(output.replaceAll("\\s+", " ")
                    .contains("Every service with that base path is generated."), output);
            Assert.assertTrue(output.contains("--module"), output);
            Assert.assertTrue(output.contains("--object-type"));
            Assert.assertTrue(output.contains("--service-name"), output);
            Assert.assertFalse(output.contains("--input"));
            Assert.assertTrue(output.contains("bal graphql <service.bal | package-directory | module-directory>"),
                    output);
            Assert.assertTrue(output.contains("$ bal graphql ./shop -o ./schemas"), output);
            Assert.assertTrue(output.contains("$ bal graphql ./shop/modules/orders -o ./schemas"), output);
            Assert.assertFalse(output.contains("service file"), output);
            Assert.assertEquals(exitCaptor.getExitCode(), 0, "Help flag should exit with code 0");
        } catch (BLauncherException | IOException e) {
            Assert.fail(e.getMessage());
        }
    }

    @Test(description = "Test that the help goes to the help stream and errors go to the other output stream")
    public void testHelpAndErrorStreams() {
        ByteArrayOutputStream help = new ByteArrayOutputStream();
        ByteArrayOutputStream errors = new ByteArrayOutputStream();

        GraphqlCmd helpCmd = new GraphqlCmd(new PrintStream(help, true, StandardCharsets.UTF_8),
                new PrintStream(errors, true, StandardCharsets.UTF_8), tmpDir, new ExitCodeCaptor());
        new CommandLine(helpCmd).parseArgs("--help");
        helpCmd.execute();
        Assert.assertTrue(help.toString(StandardCharsets.UTF_8).contains("SYNOPSIS"), help.toString());
        Assert.assertEquals(errors.toString(StandardCharsets.UTF_8), "");

        help.reset();
        GraphqlCmd errorCmd = new GraphqlCmd(new PrintStream(help, true, StandardCharsets.UTF_8),
                new PrintStream(errors, true, StandardCharsets.UTF_8), tmpDir, new ExitCodeCaptor());
        new CommandLine(errorCmd).parseArgs(BalGraphqlConfig.FILE_NAME, "-x");
        errorCmd.execute();
        Assert.assertEquals(help.toString(StandardCharsets.UTF_8), "");
        Assert.assertTrue(errors.toString(StandardCharsets.UTF_8).contains("Unknown option \"-x\""),
                errors.toString());
    }

    @Test(description = "Test that service generation outside a Ballerina package is rejected")
    public void testServiceGenerationOutsidePackage() throws IOException {
        Path outputPath = Files.createTempDirectory("no-package");
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", outputPath.toString(), "--mode", "service");
            Assert.assertTrue(output.contains(notAPackage(outputPath)), output);
            assertInvalidTarget(output, exitCaptor);
            Assert.assertFalse(Files.exists(outputPath.resolve("types.bal")), output);
        } finally {
            FileUtils.deleteDirectory(outputPath.toFile());
        }
    }

    @Test(description = "Test that client generation outside a Ballerina package is rejected")
    public void testClientGenerationOutsidePackage() throws IOException {
        Path outputPath = Files.createTempDirectory("no-package");
        try {
            Path graphqlConfigYaml = resourceDir.resolve(Paths.get("specs", "graphql.config.yaml"));
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, graphqlConfigYaml.toString(), "-o", outputPath.toString());
            Assert.assertTrue(output.contains(notAPackage(outputPath)), output);
            assertInvalidTarget(output, exitCaptor);
            Assert.assertFalse(Files.exists(outputPath.resolve("client.bal")), output);
        } finally {
            FileUtils.deleteDirectory(outputPath.toFile());
        }
    }

    @Test(description = "Test that a directory inside a Ballerina package is rejected as the output")
    public void testGenerationInPackageSubdirectory() throws IOException {
        Path subdirectory = Files.createDirectories(this.tmpDir.resolve("subdirectory"));
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", subdirectory.toString(), "--mode", "service");
            Assert.assertTrue(output.contains(notAPackage(subdirectory)), output);
            assertInvalidTarget(output, exitCaptor);
            Assert.assertFalse(Files.exists(subdirectory.resolve("types.bal")), output);
        } finally {
            FileUtils.deleteDirectory(subdirectory.toFile());
        }
    }

    @Test(description = "Test that a missing output directory outside a Ballerina package is not created")
    public void testGenerationToMissingDirectoryOutsidePackage() throws IOException {
        Path parent = Files.createTempDirectory("no-package");
        Path outputPath = parent.resolve("output");
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", outputPath.toString(), "--mode", "service");
            Assert.assertTrue(output.contains(notAPackage(outputPath)), output);
            Assert.assertFalse(Files.exists(outputPath), output);
        } finally {
            FileUtils.deleteDirectory(parent.toFile());
        }
    }

    @Test(description = "Test that the module flag writes the generated files into that module")
    public void testGenerationIntoModule() throws IOException {
        Path modulePath = this.tmpDir.resolve(Paths.get("modules", "books"));
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service",
                    "--module", "books");
            Assert.assertEquals(exitCaptor.getExitCode(), 0, output);
            Assert.assertTrue(Files.exists(modulePath.resolve("types.bal")), output);
            Assert.assertTrue(Files.exists(modulePath.resolve("service.bal")), output);
            Assert.assertFalse(Files.exists(this.tmpDir.resolve("types.bal")), output);
        } finally {
            FileUtils.deleteDirectory(this.tmpDir.resolve("modules").toFile());
        }
    }

    @Test(description = "Test that an invalid module name is rejected")
    public void testGenerationWithInvalidModuleName() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "--mode", "service",
                "--module", "my-module");
        Assert.assertTrue(output.contains("\"my-module\" is not a valid module name."), output);
        assertUsageError(output, exitCaptor);
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("modules")), output);
    }

    @Test(description = "Test that an invalid module name is reported before the output directory is checked")
    public void testInvalidModuleNameOutsidePackage() throws IOException {
        Path outputPath = Files.createTempDirectory("no-package");
        try {
            ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
            String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", outputPath.toString(), "--mode", "service",
                    "--module", "2x");
            Assert.assertTrue(output.contains("\"2x\" is not a valid module name."), output);
            Assert.assertFalse(output.contains(notAPackage(outputPath)), output);
            assertUsageError(output, exitCaptor);
        } finally {
            FileUtils.deleteDirectory(outputPath.toFile());
        }
    }

    @Test(description = "Test that an unknown option gives a clear error")
    public void testUnknownOption() throws IOException {
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, SINGLE_OBJECT_CONFIG, "-o", this.tmpDir.toString(), "-m", "service");
        Assert.assertTrue(output.contains(
                "Unknown option \"-m\". Run \"bal graphql --help\" to see the available options."), output);
        assertUsageError(output, exitCaptor);
        Assert.assertFalse(Files.exists(this.tmpDir.resolve("types.bal")), output);
    }

    @Test(description = "Test that the module flag is rejected for schema generation")
    public void testModuleWithSchemaGeneration() throws IOException {
        String service = resourceDir.resolve(Paths.get("graphqlServices", "valid", "service_1.bal")).toString();
        ExitCodeCaptor exitCaptor = new ExitCodeCaptor();
        String output = run(exitCaptor, service, "-o", this.tmpDir.toString(), "--module", "books");
        Assert.assertTrue(output.contains("The --module flag only applies to client and service generation. "
                + "It cannot be used with \"" + service + "\"."), output);
        assertUsageError(output, exitCaptor);
    }

    private static void assertUsageError(String output, ExitCodeCaptor exitCaptor) {
        Assert.assertEquals(exitCaptor.getExitCode(), 2, output);
        Assert.assertTrue(output.contains("Usage: bal graphql [OPTIONS] <input>" + System.lineSeparator()
                + "Try 'bal graphql --help' for more information."), output);
    }

    private static void assertInvalidTarget(String output, ExitCodeCaptor exitCaptor) {
        Assert.assertEquals(exitCaptor.getExitCode(), 3, output);
        Assert.assertFalse(output.contains("Usage: bal graphql"), output);
    }

    private String run(ExitCodeCaptor exitCaptor, String... args) throws IOException {
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, tmpDir, exitCaptor);
        new CommandLine(graphqlCmd).parseArgs(args);
        graphqlCmd.execute();
        return readOutput(true);
    }

    private String run(ExitCodeCaptor exitCaptor, OverwritePrompt overwritePrompt, String... args)
            throws IOException {
        GraphqlCmd graphqlCmd = new GraphqlCmd(printStream, printStream, tmpDir, exitCaptor, overwritePrompt);
        new CommandLine(graphqlCmd).parseArgs(args);
        graphqlCmd.execute();
        return readOutput(true);
    }

    private static OverwritePrompt recordingPrompt(List<String> questions) {
        return question -> {
            questions.add(question);
            return Optional.of("y");
        };
    }

    private static String notAPackage(Path outputPath) {
        return "\"" + outputPath.toAbsolutePath().normalize() + "\" is not a Ballerina package. "
                + "Run the command from the package root, or use -o to point to it.";
    }

    private static Path displayPath(Path filePath) {
        return Path.of("").toAbsolutePath().relativize(filePath.toAbsolutePath());
    }

    private static List<String> createdFiles(String output) {
        return output.lines().filter(line -> line.startsWith(CREATED_FILE_PREFIX)).toList();
    }
}
