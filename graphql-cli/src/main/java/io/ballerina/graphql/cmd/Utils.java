/*
 *  Copyright (c) 2022, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
 *
 *  WSO2 Inc. licenses this file to you under the Apache License,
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

package io.ballerina.graphql.cmd;

import graphql.introspection.IntrospectionResultToSchema;
import graphql.language.Document;
import graphql.schema.GraphQLSchema;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import graphql.schema.idl.errors.SchemaProblem;
import io.ballerina.graphql.cmd.config.SchemaConfig;
import io.ballerina.graphql.cmd.config.SchemaSource;
import io.ballerina.graphql.exception.SDLValidationException;
import io.ballerina.graphql.exception.ValidationException;
import io.ballerina.graphql.generator.GraphqlProject;
import io.ballerina.graphql.generator.introspection.IntrospectionException;
import io.ballerina.graphql.generator.introspection.Introspector;
import io.ballerina.tools.diagnostics.DiagnosticInfo;
import io.ballerina.tools.diagnostics.DiagnosticSeverity;
import io.ballerina.tools.diagnostics.Location;
import io.ballerina.tools.text.LinePosition;
import io.ballerina.tools.text.LineRange;
import io.ballerina.tools.text.TextRange;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;

/**
 * Utility class for GraphQL code generation command line tool.
 */
public class Utils {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    /**
     * Extracts the schema content.
     *
     * @param schema                                the path to the schema file
     * @return                                      the schema content
     * @throws IOException                          If an I/O error occurs
     */
    public static String extractSchemaContent(String schema) throws IOException {
        File schemaFile = new File(schema);
        Path schemaPath = Paths.get(schemaFile.getCanonicalPath());
        return String.join(Constants.NEW_LINE, Files.readAllLines(schemaPath));
    }

    /**
     * Resolves the {@code GraphQLSchema} for a balGraphQL.toml schema section whose source is "url" or
     * "introspection". A "url" source is fetched with a plain HTTP GET and its response body is treated as the
     * schema SDL text, as if it were a hosted schema file. An "introspection" source is queried with a GraphQL
     * introspection request, since the endpoint is a live GraphQL API rather than a static file.
     *
     * @param schemaConfig                           the schema section of the balGraphQL.toml configuration file
     * @return                                       the resolved {@code GraphQLSchema} instance
     * @throws IntrospectionException                 If an error occurs while fetching or introspecting the schema
     * @throws SchemaProblem                         If the fetched content is not a valid GraphQL SDL document
     */
    public static GraphQLSchema resolveGraphQLSchema(SchemaConfig schemaConfig)
            throws IntrospectionException, SchemaProblem {
        if (schemaConfig.source() == SchemaSource.URL) {
            String sdlContent = fetchRemoteSchemaContent(schemaConfig.url(), schemaConfig.headers());
            return getGraphQLSchemaFromSdlContent(sdlContent);
        }
        return getGraphQLSchemaFromIntrospection(schemaConfig.endpoint(), schemaConfig.headers());
    }

    private static String fetchRemoteSchemaContent(String url, Map<String, String> headers)
            throws IntrospectionException {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url)).timeout(REQUEST_TIMEOUT).GET();
            if (headers != null) {
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    builder.header(header.getKey(), header.getValue());
                }
            }
            HttpResponse<String> response = HttpClient.newBuilder()
                    .connectTimeout(CONNECT_TIMEOUT)
                    .build()
                    .send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IntrospectionException(String.format(
                        "Failed to fetch the GraphQL schema from \"%s\". Received HTTP status %d.",
                        url, response.statusCode()));
            }
            return response.body();
        } catch (InterruptedException | IOException e) {
            throw new IntrospectionException(String.format("Failed to fetch the GraphQL schema from \"%s\".%s",
                    url, e.getMessage() != null ? "\n" + e.getMessage() : ""));
        }
    }

    private static GraphQLSchema getGraphQLSchemaFromSdlContent(String sdlContent) {
        SchemaParser schemaParser = new SchemaParser();
        SchemaGenerator schemaGenerator = new SchemaGenerator();
        TypeDefinitionRegistry typeRegistry = schemaParser.parse(sdlContent);
        return schemaGenerator.makeExecutableSchema(typeRegistry, RuntimeWiring.MOCKED_WIRING);
    }

    private static GraphQLSchema getGraphQLSchemaFromIntrospection(String endpoint, Map<String, String> headers)
            throws IntrospectionException {
        Map<String, Object> introspectionResult = Introspector.getInstance().getIntrospectionResult(endpoint,
                headers);
        IntrospectionResultToSchema introspectionResultToSchema = new IntrospectionResultToSchema();
        Document introspectSchema = introspectionResultToSchema.createSchemaDefinition(introspectionResult);
        SchemaParser schemaParser = new SchemaParser();
        SchemaGenerator schemaGenerator = new SchemaGenerator();
        TypeDefinitionRegistry typeRegistry = schemaParser.buildRegistry(introspectSchema);
        return schemaGenerator.makeExecutableSchema(typeRegistry, RuntimeWiring.MOCKED_WIRING);
    }

    /**
     * This util method is used to generate {@code Diagnostic} for graphql command errors.
     */
    public static GraphqlDiagnostic constructGraphqlDiagnostic(String code, String message, DiagnosticSeverity severity,
                                                               Location location, Object... args) {
        DiagnosticInfo diagnosticInfo = new DiagnosticInfo(code, message, severity);
        if (location == null) {
            location = new NullLocation();
        }
        return new GraphqlDiagnostic(diagnosticInfo, location, Collections.emptyList(), args);
    }

    /**
     * This {@code NullLocation} represents the null location allocation for scenarios which has no location.
     */
    public static class NullLocation implements Location {
        @Override
        public LineRange lineRange() {
            LinePosition from = LinePosition.from(0, 0);
            return LineRange.from("", from, from);
        }

        @Override
        public TextRange textRange() {
            return TextRange.from(0, 0);
        }
    }

    /**
     * Reads and validates the GraphQL schema (SDL) file of the given project.
     *
     * @param project the instance of the Graphql project
     * @throws ValidationException when a validation error occurs
     * @throws IOException         If an I/O error occurs
     */
    public static void validateGraphqlProject(GraphqlProject project) throws ValidationException, IOException {
        try {
            project.setGraphQLSchema(getGraphQLSchemaFromSdlContent(extractSchemaContent(project.getSchema())));
        } catch (SchemaProblem e) {
            throw new SDLValidationException("GraphQL SDL validation failed.", e.getErrors(), project.getName());
        }
    }
}
