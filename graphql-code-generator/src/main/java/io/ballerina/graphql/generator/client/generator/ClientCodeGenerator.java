/*
 *  Copyright (c) 2023, WSO2 LLC. (http://www.wso2.org) All Rights Reserved.
 *
 *  WSO2 LLC. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied.  See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */

package io.ballerina.graphql.generator.client.generator;

import graphql.language.Document;
import graphql.parser.Parser;
import io.ballerina.graphql.generator.CodeGenerator;
import io.ballerina.graphql.generator.GraphqlProject;
import io.ballerina.graphql.generator.client.GraphqlClientProject;
import io.ballerina.graphql.generator.client.emitter.ClientEmitter;
import io.ballerina.graphql.generator.client.emitter.ConfigEmitter;
import io.ballerina.graphql.generator.client.emitter.TypesEmitter;
import io.ballerina.graphql.generator.client.exception.ClientCodeGenerationException;
import io.ballerina.graphql.generator.client.exception.ClientGenerationException;
import io.ballerina.graphql.generator.client.mapper.ClientModelMapper;
import io.ballerina.graphql.generator.client.model.ClientModel;
import io.ballerina.graphql.generator.client.pojo.Default;
import io.ballerina.graphql.generator.client.pojo.Extension;
import io.ballerina.graphql.generator.utils.GeneratedFile;
import org.ballerinalang.formatter.core.Formatter;
import org.ballerinalang.formatter.core.FormatterException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Generates a Ballerina client from a GraphQL schema and the query documents run against it: the
 * {@code client.bal}, {@code types.bal} and {@code config.bal} files.
 */
public class ClientCodeGenerator extends CodeGenerator {

    public static final String CLIENT_FILE_NAME = "client.bal";
    public static final String TYPES_FILE_NAME = "types.bal";
    public static final String CONFIG_FILE_NAME = "config.bal";
    private static final String CLIENT_NAME = "GraphqlClient";
    private static final String NO_URL = null;
    private static final Map<String, String> NO_HEADERS = null;
    private static final String ERROR_READ_DOCUMENT = "Could not read the document \"%s\": %s";
    private static final String ERROR_FORMAT = "Could not format the generated %s file: %s";
    private static final String ERROR_WRITE = "Could not write the generated files: %s";

    @Override
    public void generate(GraphqlProject project) throws ClientCodeGenerationException {
        try {
            writeGeneratedSources(generateBalSources((GraphqlClientProject) project),
                    Path.of(project.getOutputPath()));
        } catch (IOException e) {
            throw new ClientGenerationException(String.format(ERROR_WRITE, e.getMessage()), e);
        }
    }

    /**
     * Generates the client files, taking the endpoint URL and headers from the {@code extensions} of a
     * {@code graphql.config.yaml} project.
     *
     * @param project the client project
     * @return the generated files
     * @throws ClientGenerationException if the client cannot be generated
     */
    public List<GeneratedFile> generateBalSources(GraphqlClientProject project) throws ClientGenerationException {
        Default endpoint = defaultEndpoint(project.getExtensions());
        return endpoint == null ? generateBalSources(project, NO_URL, NO_HEADERS)
                : generateBalSources(project, endpoint.getUrl(), endpoint.getHeaders());
    }

    /**
     * Generates the client files.
     *
     * @param project     the client project
     * @param endpointUrl the default URL of the GraphQL service, or null if it must be set in {@code Config.toml}
     * @param headers     the headers sent with each request, used for the auth and API keys config, or null
     * @return the generated files
     * @throws ClientGenerationException if the client cannot be generated
     */
    public List<GeneratedFile> generateBalSources(GraphqlClientProject project, String endpointUrl,
                                                Map<String, String> headers) throws ClientGenerationException {
        ClientModel model = new ClientModelMapper(project.getGraphQLSchema())
                .map(CLIENT_NAME, documents(project.getDocuments()), endpointUrl, headers);
        return List.of(
                source(project, GeneratedFile.GenFileType.GEN_SRC, CLIENT_FILE_NAME, model, ClientEmitter::emit),
                source(project, GeneratedFile.GenFileType.MODEL_SRC, TYPES_FILE_NAME, model, TypesEmitter::emit),
                source(project, GeneratedFile.GenFileType.CONFIG_SRC, CONFIG_FILE_NAME, model, ConfigEmitter::emit));
    }

    private static Default defaultEndpoint(Extension extensions) {
        if (extensions == null || extensions.getEndpoints() == null) {
            return null;
        }
        return extensions.getEndpoints().getDefaultName();
    }

    private static List<Document> documents(List<String> paths) throws ClientGenerationException {
        Parser parser = new Parser();
        List<Document> documents = new ArrayList<>();
        for (String path : paths) {
            try {
                documents.add(parser.parseDocument(Files.readString(Path.of(path))));
            } catch (IOException e) {
                throw new ClientGenerationException(String.format(ERROR_READ_DOCUMENT, path, e.getMessage()), e);
            }
        }
        return documents;
    }

    private static GeneratedFile source(GraphqlClientProject project, GeneratedFile.GenFileType type,
                                        String fileName, ClientModel model, Function<ClientModel, String> emitter)
            throws ClientGenerationException {
        try {
            return new GeneratedFile(type, project.getName(), fileName, Formatter.format(emitter.apply(model)));
        } catch (FormatterException e) {
            throw new ClientGenerationException(String.format(ERROR_FORMAT, fileName, e.getMessage()), e);
        }
    }
}
