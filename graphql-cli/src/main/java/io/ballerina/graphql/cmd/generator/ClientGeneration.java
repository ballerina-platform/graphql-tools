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
import io.ballerina.graphql.cmd.Utils;
import io.ballerina.graphql.cmd.config.BalGraphqlConfig;
import io.ballerina.graphql.cmd.config.SchemaConfig;
import io.ballerina.graphql.cmd.config.SchemaSource;
import io.ballerina.graphql.cmd.pojo.Config;
import io.ballerina.graphql.cmd.pojo.Project;
import io.ballerina.graphql.exception.GenerationException;
import io.ballerina.graphql.exception.ParseException;
import io.ballerina.graphql.exception.SDLValidationException;
import io.ballerina.graphql.exception.ValidationException;
import io.ballerina.graphql.generator.client.GraphqlClientProject;
import io.ballerina.graphql.generator.client.exception.ClientCodeGenerationException;
import io.ballerina.graphql.generator.client.exception.ClientGenerationException;
import io.ballerina.graphql.generator.client.generator.ClientCodeGenerator;
import io.ballerina.graphql.generator.client.pojo.Extension;
import io.ballerina.graphql.generator.introspection.IntrospectionException;
import io.ballerina.graphql.generator.utils.CodeGeneratorUtils;
import io.ballerina.graphql.generator.utils.GeneratedFile;
import io.ballerina.graphql.validator.ConfigValidator;
import io.ballerina.graphql.validator.QueryValidator;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.ballerina.graphql.cmd.Constants.MESSAGE_FOR_EMPTY_CONFIGURATION_FILE;
import static io.ballerina.graphql.cmd.Constants.MESSAGE_FOR_INVALID_CONFIGURATION_FILE_CONTENT;
import static io.ballerina.graphql.generator.GraphqlProject.ROOT_PROJECT_NAME;

/**
 * Generates a Ballerina client for a given GraphQL configuration file.
 */
public class ClientGeneration implements Generator {

    private static final String ERROR_MISSING_DOCUMENTS =
            "The balGraphQL.toml file is missing the \"documents\" field, which is required for client generation.";
    private static final String NO_URL = null;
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
        this.projects = this.balGraphqlConfig == null ? populateProjectsFromYamlConfig()
                : populateProjectsFromBalGraphqlConfig();
        try {
            for (GraphqlClientProject project : this.projects) {
                // A "url" or "introspection" project already had its schema fetched and attached while it was
                // being populated, since that requires dispatching on the configured schema source rather than
                // Utils.validateGraphqlProject's URL-prefix-implies-introspection inference.
                if (project.getGraphQLSchema() == null) {
                    Utils.validateGraphqlProject(project);
                }
                QueryValidator.getInstance().validate(project);
            }
        } catch (IOException | ValidationException e) {
            throw new GenerationException(e);
        }
    }

    private List<GraphqlClientProject> populateProjectsFromYamlConfig() throws GenerationException {
        try {
            Config config = readConfig(context.getInputPath());
            ConfigValidator.getInstance().validate(config);
            return populateProjects(config);
        } catch (ParseException | IOException | ValidationException e) {
            throw new GenerationException(e);
        }
    }

    private List<GraphqlClientProject> populateProjectsFromBalGraphqlConfig() throws GenerationException {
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
            String schema = configDirectory.resolve(schemaConfig.path()).normalize().toString();
            graphqlClientProjects.add(new GraphqlClientProject(ROOT_PROJECT_NAME, schema, documents, null,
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
        GraphqlClientProject project = new GraphqlClientProject(ROOT_PROJECT_NAME, schemaLocation, documents, null,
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
                List<GeneratedFile> sources = this.balGraphqlConfig == null
                        ? this.clientCodeGenerator.generateBalSources(project)
                        : this.clientCodeGenerator.generateBalSources(project, endpointUrl());
                this.generatedSources.put(project, LicenseHeader.addTo(sources, this.licenseHeader));
            } catch (ClientGenerationException e) {
                throw new GenerationException(e);
            }
        }
    }

    // An introspected endpoint is the GraphQL service itself, so it is the default service URL.
    private String endpointUrl() {
        SchemaConfig schemaConfig = this.balGraphqlConfig.schema();
        return schemaConfig.source() == SchemaSource.INTROSPECTION ? schemaConfig.endpoint() : NO_URL;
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

    private Config readConfig(String filePath) throws FileNotFoundException, ParseException {
        try {
            InputStream inputStream = new FileInputStream(new File(filePath));
            Constructor constructor = Utils.getProcessedConstructor();
            Yaml yaml = new Yaml(constructor);
            Config config = yaml.load(inputStream);
            if (config == null) {
                throw new ParseException(MESSAGE_FOR_EMPTY_CONFIGURATION_FILE);
            }
            return config;
        } catch (YAMLException e) {
            throw new ParseException(MESSAGE_FOR_INVALID_CONFIGURATION_FILE_CONTENT + e.getMessage());
        }
    }

    private List<GraphqlClientProject> populateProjects(Config config) {
        List<GraphqlClientProject> graphqlClientProjects = new ArrayList<>();
        String schema = config.getSchema();
        List<String> documents = config.getDocuments();
        Extension extensions = config.getExtensions();
        Map<String, Project> configProjects = config.getProjects();
        String targetOutputPath = this.outputPath.toString();

        if (schema != null || documents != null || extensions != null) {
            graphqlClientProjects.add(new GraphqlClientProject(ROOT_PROJECT_NAME, schema, documents, extensions,
                    targetOutputPath));
        }

        if (configProjects != null) {
            for (String projectName : configProjects.keySet()) {
                graphqlClientProjects.add(new GraphqlClientProject(projectName,
                        configProjects.get(projectName).getSchema(),
                        configProjects.get(projectName).getDocuments(),
                        configProjects.get(projectName).getExtensions(),
                        targetOutputPath));
            }
        }
        return graphqlClientProjects;
    }
}
