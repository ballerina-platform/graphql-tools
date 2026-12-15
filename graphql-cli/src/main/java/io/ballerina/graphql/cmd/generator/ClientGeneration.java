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

import graphql.schema.idl.errors.SchemaProblem;
import io.ballerina.graphql.cmd.Constants;
import io.ballerina.graphql.cmd.Utils;
import io.ballerina.graphql.cmd.config.BalGraphqlConfig;
import io.ballerina.graphql.cmd.config.SchemaConfig;
import io.ballerina.graphql.cmd.config.SchemaSource;
import io.ballerina.graphql.exception.GenerationException;
import io.ballerina.graphql.exception.SDLValidationException;
import io.ballerina.graphql.exception.ValidationException;
import io.ballerina.graphql.generator.client.GraphqlClientProject;
import io.ballerina.graphql.generator.client.exception.ClientCodeGenerationException;
import io.ballerina.graphql.generator.client.exception.ClientGenerationException;
import io.ballerina.graphql.generator.client.generator.ClientCodeGenerator;
import io.ballerina.graphql.generator.introspection.IntrospectionException;
import io.ballerina.graphql.generator.utils.CodeGeneratorUtils;
import io.ballerina.graphql.generator.utils.GeneratedFile;
import io.ballerina.graphql.validator.QueryValidator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.ballerina.graphql.generator.GraphqlProject.ROOT_PROJECT_NAME;

/**
 * Generates a Ballerina client for a balGraphQL.toml file.
 */
public class ClientGeneration implements Generator {

    private static final String ERROR_MISSING_DOCUMENTS =
            "The balGraphQL.toml file is missing the \"documents\" field, which is required for client generation.";
    private static final String SUCCESS_MESSAGE =
            "The client generation process is complete. The following files were written.";
    private static final String CREATED_FILE_FORMAT = "-- %s";

    private final GenerationContext context;
    private final BalGraphqlConfig balGraphqlConfig;
    private final ClientCodeGenerator clientCodeGenerator;
    private Path outputPath;
    private List<GraphqlClientProject> projects;
    private String licenseHeader;
    private final Map<GraphqlClientProject, List<GeneratedFile>> generatedSources = new LinkedHashMap<>();

    public ClientGeneration(GenerationContext context, BalGraphqlConfig balGraphqlConfig) {
        this.context = context;
        this.balGraphqlConfig = balGraphqlConfig;
        this.clientCodeGenerator = new ClientCodeGenerator();
    }

    @Override
    public void validate() throws GenerationException {
        this.outputPath = PackageOutput.resolve(context.getTargetOutputPath(), context.getModuleName()).outputPath();
        this.licenseHeader = LicenseHeader.read(context.getLicensePath(), context.getExecutionPath());
        this.projects = populateProjects();
        try {
            for (GraphqlClientProject project : this.projects) {
                // A "url" or "introspection" schema is already fetched, so only a schema file is read here.
                if (project.getGraphQLSchema() == null) {
                    Utils.validateGraphqlProject(project);
                }
                QueryValidator.getInstance().validate(project);
            }
        } catch (IOException | ValidationException e) {
            throw new GenerationException(e);
        }
    }

    private List<GraphqlClientProject> populateProjects() throws GenerationException {
        if (!this.balGraphqlConfig.hasDocuments()) {
            throw new GenerationException(ERROR_MISSING_DOCUMENTS);
        }
        SchemaConfig schemaConfig = this.balGraphqlConfig.schema();
        Path configDirectory = Paths.get(context.getInputPath()).toAbsolutePath().getParent();
        List<String> documents = new ArrayList<>();
        for (String document : this.balGraphqlConfig.documents()) {
            documents.add(configDirectory.resolve(document).normalize().toString());
        }
        List<GraphqlClientProject> graphqlClientProjects = new ArrayList<>();
        if (schemaConfig.source() == SchemaSource.FILE) {
            Path schemaPath = configDirectory.resolve(schemaConfig.path()).normalize();
            if (!Files.isRegularFile(schemaPath)) {
                throw new GenerationException(String.format(Constants.MESSAGE_MISSING_SCHEMA_FILE, schemaPath));
            }
            String schema = schemaPath.toString();
            graphqlClientProjects.add(new GraphqlClientProject(ROOT_PROJECT_NAME, schema, documents,
                    this.outputPath.toString()));
            return graphqlClientProjects;
        }
        graphqlClientProjects.add(populateRemoteSchemaProject(schemaConfig, documents));
        return graphqlClientProjects;
    }

    private GraphqlClientProject populateRemoteSchemaProject(SchemaConfig schemaConfig, List<String> documents)
            throws GenerationException {
        String schemaLocation = schemaConfig.source() == SchemaSource.URL
                ? schemaConfig.url() : schemaConfig.endpoint();
        GraphqlClientProject project = new GraphqlClientProject(ROOT_PROJECT_NAME, schemaLocation, documents,
                this.outputPath.toString());
        try {
            project.setGraphQLSchema(Utils.resolveGraphQLSchema(schemaConfig));
        } catch (IntrospectionException e) {
            throw new GenerationException(new ValidationException(e.getMessage(), project.getName()));
        } catch (SchemaProblem e) {
            throw new GenerationException(new SDLValidationException("GraphQL SDL validation failed.",
                    e.getErrors(), project.getName()));
        }
        return project;
    }

    @Override
    public void generate() throws GenerationException {
        for (GraphqlClientProject project : this.projects) {
            try {
                List<GeneratedFile> sources = this.clientCodeGenerator.generateBalSources(project);
                this.generatedSources.put(project, LicenseHeader.addTo(sources, this.licenseHeader));
            } catch (ClientGenerationException e) {
                throw new GenerationException(e);
            }
        }
    }

    @Override
    public List<Path> outputFiles() {
        // Only the sources writeGeneratedSources writes are listed.
        List<Path> outputFiles = new ArrayList<>();
        this.generatedSources.forEach((project, sources) -> sources.stream()
                .filter(source -> source.getType().isOverwritable())
                .forEach(source -> outputFiles.add(
                        CodeGeneratorUtils.resolveFilePath(source, Path.of(project.getOutputPath())))));
        return outputFiles;
    }

    @Override
    public void write() throws GenerationException {
        for (Map.Entry<GraphqlClientProject, List<GeneratedFile>> entry : this.generatedSources.entrySet()) {
            GraphqlClientProject project = entry.getKey();
            Path projectOutputPath = Path.of(project.getOutputPath());
            try {
                this.clientCodeGenerator.writeGeneratedSources(entry.getValue(), projectOutputPath);
            } catch (IOException e) {
                throw new GenerationException(new ClientCodeGenerationException(e.getMessage(), project.getName()));
            }
        }
        context.getOutStream().println(SUCCESS_MESSAGE);
        outputFiles().forEach(filePath -> context.getOutStream().println(String.format(CREATED_FILE_FORMAT,
                OutputFileGuard.displayPath(filePath))));
    }
}
