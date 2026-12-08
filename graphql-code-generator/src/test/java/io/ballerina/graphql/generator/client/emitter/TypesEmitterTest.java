/*
 *  Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com) All Rights Reserved.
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

package io.ballerina.graphql.generator.client.emitter;

import graphql.parser.Parser;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.UnExecutableSchemaGenerator;
import io.ballerina.graphql.generator.client.exception.ClientGenerationException;
import io.ballerina.graphql.generator.client.mapper.ClientModelMapper;
import org.ballerinalang.formatter.core.Formatter;
import org.ballerinalang.formatter.core.FormatterException;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tests writing the types file of a client.
 */
public class TypesEmitterTest {

    private static final String CLIENT_NAME = "GraphqlClient";
    private static final String URL = "http://localhost:9090/graphql";
    private static final String LAST_CONNECTION_CONFIG_LINE = "public const CHUNKING_NEVER = \"NEVER\";\n";
    private static final ClientModelMapper MAPPER = new ClientModelMapper(UnExecutableSchemaGenerator
            .makeUnExecutableSchema(new SchemaParser().parse("""
                    type Query {
                        country(code: ID!): Country
                        countries(filter: CountryFilter): [Country!]!
                    }

                    type Country {
                        code: ID!
                        name: String!
                        status: Status
                        languages: [Language!]
                        continent: Continent!
                    }

                    type Language {
                        name: String
                    }

                    type Continent {
                        name: String!
                    }

                    input CountryFilter {
                        status: Status
                        name: String = "Sri Lanka"
                    }

                    "The status of a country."
                    enum Status {
                        ACTIVE
                        INACTIVE
                    }
                    """)));

    @Test(description = "Test writing the whole types file of a client without authentication")
    public void testEmit() throws ClientGenerationException, FormatterException, IOException {
        Assert.assertEquals(emit("query country { country(code: \"LK\") { name } }", null),
                resource("clientGen/types/types.bal"));
    }

    @DataProvider(name = "authFields")
    public Object[][] authFields() {
        return new Object[][]{
                {"Basic dXNlcjpwYXNz", "graphql:CredentialsConfig"},
                {"Bearer token", "graphql:BearerTokenConfig"}
        };
    }

    @Test(description = "Test writing the auth field of the connection config", dataProvider = "authFields")
    public void testEmitAuthField(String authorization, String expectedAuthType)
            throws ClientGenerationException, FormatterException {
        String types = emit("query country { country(code: \"LK\") { name } }",
                headers("Authorization", authorization));

        Assert.assertTrue(types.contains("""
                public type ConnectionConfig record {|
                    # Configurations related to client authentication
                    %s auth;
                    # Configurations related to HTTP/1.x protocol
                """.formatted(expectedAuthType)), types);
    }

    @Test(description = "Test writing the API keys config")
    public void testEmitApiKeysConfig() throws ClientGenerationException, FormatterException {
        String types = emit("query country { country(code: \"LK\") { name } }",
                headers("x-api-key", "key", "Token", "token"));

        Assert.assertEquals(afterConnectionConfig(types), """

                # Provides the API keys sent as headers with each request.
                public type ApiKeysConfig record {|
                    # The value of the `x-api-key` header
                    @display {label: "", kind: "password"}
                    string x\\-api\\-key;
                    # The value of the `Token` header
                    @display {label: "", kind: "password"}
                    string Token;
                |};

                public type CountryResponse record {|
                    *graphql:GenericResponseWithErrors;
                    record {|
                        record {|
                            string name;
                        |}? country;
                    |} data;
                |};
                """);
    }

    @Test(description = "Test writing the input types, enums and nested response types the operations use")
    public void testEmitOperationTypes() throws ClientGenerationException, FormatterException {
        String types = emit("""
                query countries($filter: CountryFilter) {
                    countries(filter: $filter) {
                        code
                        status
                        languages { name }
                        continent { name }
                    }
                }
                """, null);

        Assert.assertEquals(afterConnectionConfig(types), """

                public type CountryFilter record {|
                    Status? status;
                    string? name = "Sri Lanka";
                |};

                # The status of a country.
                public enum Status {
                    ACTIVE,
                    INACTIVE
                }

                public type CountriesResponse record {|
                    *graphql:GenericResponseWithErrors;
                    record {|
                        record {|
                            string code;
                            Status? status;
                            record {|
                                string? name;
                            |}[]? languages;
                            record {|
                                string name;
                            |} continent;
                        |}[] countries;
                    |} data;
                |};
                """);
    }

    @Test(description = "Test writing one response type for each operation")
    public void testEmitResponseTypePerOperation() throws ClientGenerationException, FormatterException {
        String types = emit("""
                query country { country(code: "LK") { name } }
                query countries { countries { name } }
                """, null);

        Assert.assertEquals(afterConnectionConfig(types), """

                public type CountryResponse record {|
                    *graphql:GenericResponseWithErrors;
                    record {|
                        record {|
                            string name;
                        |}? country;
                    |} data;
                |};

                public type CountriesResponse record {|
                    *graphql:GenericResponseWithErrors;
                    record {|
                        record {|
                            string name;
                        |}[] countries;
                    |} data;
                |};
                """);
    }

    private static String emit(String document, Map<String, String> headers)
            throws ClientGenerationException, FormatterException {
        return Formatter.format(TypesEmitter.emit(MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document)), URL,
                headers)));
    }

    private static String afterConnectionConfig(String types) {
        return types.substring(types.indexOf(LAST_CONNECTION_CONFIG_LINE) + LAST_CONNECTION_CONFIG_LINE.length());
    }

    private static Map<String, String> headers(String... namesAndValues) {
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            headers.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return headers;
    }

    private static String resource(String path) throws IOException {
        try (InputStream stream = TypesEmitterTest.class.getClassLoader().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
