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
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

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
                        search(input: SearchInput!): [Country!]!
                    }

                    input SearchInput {
                        "The text to search for"
                        text: String!
                        status: Status
                        name: String = "Sri Lanka"
                        limit: Int! = 10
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

    @Test(description = "Test writing the whole types file of a client")
    public void testEmit() throws ClientGenerationException, FormatterException, IOException {
        Assert.assertEquals(emit("query country { country(code: \"LK\") { name } }"),
                resource("clientGen/types/types.bal"));
    }

    @Test(description = "Test that the connection config has the headers sent with each request")
    public void testEmitHeadersField() throws ClientGenerationException, FormatterException {
        String types = emit("query country { country(code: \"LK\") { name } }");

        Assert.assertTrue(types.contains("""
                public type ConnectionConfig record {|
                    # Headers sent with every request, such as an `Authorization` header or an API key
                    map<string|string[]> headers?;
                    # Configurations related to HTTP/1.x protocol
                """), types);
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
                """);

        Assert.assertEquals(afterConnectionConfig(types), """

                public type CountryFilter record {|
                    Status? status?;
                    string? name?;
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

    @Test(description = "Test that input fields that can be left out are optional and have no default value")
    public void testEmitOptionalInputFields() throws ClientGenerationException, FormatterException {
        String types = emit("query search($input: SearchInput!) { search(input: $input) { name } }");

        Assert.assertTrue(types.contains("""
                public type SearchInput record {|
                    # The text to search for
                    string text;
                    Status? status?;
                    string? name?;
                    int 'limit?;
                |};
                """), types);
    }

    @Test(description = "Test that response fields under @include or @skip are optional")
    public void testEmitConditionalResponseFields() throws ClientGenerationException, FormatterException {
        String types = emit("""
                query country($full: Boolean!) {
                    country(code: "LK") {
                        code
                        name @include(if: $full)
                        status @skip(if: $full)
                    }
                }
                """);

        Assert.assertEquals(afterConnectionConfig(types), """

                # The status of a country.
                public enum Status {
                    ACTIVE,
                    INACTIVE
                }

                public type CountryResponse record {|
                    *graphql:GenericResponseWithErrors;
                    record {|
                        record {|
                            string code;
                            string name?;
                            Status? status?;
                        |}? country;
                    |} data;
                |};
                """);
    }

    @Test(description = "Test writing one response type for each operation")
    public void testEmitResponseTypePerOperation() throws ClientGenerationException, FormatterException {
        String types = emit("""
                query country { country(code: "LK") { name } }
                query countries { countries { name } }
                """);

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

    private static String emit(String document) throws ClientGenerationException, FormatterException {
        return Formatter.format(TypesEmitter.emit(MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document)), URL)));
    }

    private static String afterConnectionConfig(String types) {
        return types.substring(types.indexOf(LAST_CONNECTION_CONFIG_LINE) + LAST_CONNECTION_CONFIG_LINE.length());
    }

    private static String resource(String path) throws IOException {
        try (InputStream stream = TypesEmitterTest.class.getClassLoader().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
