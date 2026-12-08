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
 * Tests writing the client file.
 */
public class ClientEmitterTest {

    private static final String CLIENT_NAME = "GraphqlClient";
    private static final String URL = "http://localhost:9090/graphql";
    private static final String COUNTRY_QUERY = "query country($code: ID!) { country(code: $code) { name } }";
    private static final ClientModelMapper MAPPER = new ClientModelMapper(UnExecutableSchemaGenerator
            .makeUnExecutableSchema(new SchemaParser().parse("""
                    type Query {
                        country(code: ID!): Country
                        countries(filter: CountryFilter, type: String): [Country!]!
                    }

                    type Mutation {
                        addCountry(name: String!): Country!
                    }

                    type Country {
                        code: ID!
                        name: String!
                    }

                    input CountryFilter {
                        name: String
                    }
                    """)));

    @Test(description = "Test writing the whole client file without authentication")
    public void testEmit() throws ClientGenerationException, FormatterException, IOException {
        Assert.assertEquals(emit("""
                query country($code: ID!) { country(code: $code) { name } }
                mutation addCountry($name: String!) { addCountry(name: $name) { code } }
                """, null), resource("clientGen/client/client.bal"));
    }

    @DataProvider(name = "auth")
    public Object[][] auth() {
        return new Object[][]{
                {headers(), "string serviceUrl, ConnectionConfig config = {}"},
                {headers("Authorization", "Basic dXNlcjpwYXNz"), "string serviceUrl, ConnectionConfig config"},
                {headers("Authorization", "Bearer token"), "string serviceUrl, ConnectionConfig config"},
                {headers("x-api-key", "key"),
                        "string serviceUrl, ApiKeysConfig apiKeysConfig, ConnectionConfig config = {}"},
                {headers("Authorization", "Bearer token", "x-api-key", "key"),
                        "string serviceUrl, ConnectionConfig config, ApiKeysConfig apiKeysConfig"}
        };
    }

    @Test(description = "Test writing the init parameters for each kind of authentication", dataProvider = "auth")
    public void testEmitInitParameters(Map<String, String> headers, String expectedParameters)
            throws ClientGenerationException, FormatterException {
        String client = emit(COUNTRY_QUERY, headers);

        Assert.assertTrue(client.contains("public isolated function init(" + expectedParameters
                + ") returns graphql:ClientError? {"), client);
    }

    @Test(description = "Test that the API keys are stored and sent as headers with each request")
    public void testEmitApiKeys() throws ClientGenerationException, FormatterException {
        String client = emit(COUNTRY_QUERY, headers("x-api-key", "key"));

        Assert.assertTrue(client.contains("""
                    final graphql:Client graphqlClient;
                    final readonly & ApiKeysConfig apiKeysConfig;
                """), client);
        Assert.assertTrue(client.contains("""
                        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));
                        self.apiKeysConfig = apiKeysConfig.cloneReadOnly();
                """), client);
        Assert.assertTrue(client.contains("""
                        return self.graphqlClient->query(document, {"code": code}, headers = self.apiKeysConfig);
                """), client);
    }

    @Test(description = "Test writing required parameters first, optional ones last and keywords quoted")
    public void testEmitParameters() throws ClientGenerationException, FormatterException {
        String client = emit("""
                query countries($filter: CountryFilter, $type: String, $code: ID!) {
                    countries(filter: $filter, type: $type) { name }
                    country(code: $code) { name }
                }
                """, null);

        Assert.assertTrue(client.contains("""
                    remote isolated function countries(string code, CountryFilter? filter = (), string? 'type = ()) \
                returns CountriesResponse|graphql:ClientError {
                """), client);
        Assert.assertTrue(client.contains("""
                        return self.graphqlClient->query(document, {"code": code, "filter": filter, "type": 'type});
                """), client);
    }

    @Test(description = "Test writing a function without variables")
    public void testEmitWithoutVariables() throws ClientGenerationException, FormatterException {
        String client = emit("query countries { countries { name } }", null);

        Assert.assertTrue(client.contains("""
                    remote isolated function countries() returns CountriesResponse|graphql:ClientError {
                        string document = string `query countries {
                  countries {
                    name
                  }
                }`;
                        return self.graphqlClient->query(document);
                    }
                """), client);
    }

    @Test(description = "Test that backticks and interpolations in the document are escaped")
    public void testEmitEscapedDocument() throws ClientGenerationException, FormatterException {
        String client = emit("query country { country(code: \"a`b${c}\") { name } }", null);

        Assert.assertTrue(client.contains("""
                  country(code: "a${"`"}b${"${"}c}") {
                """), client);
    }

    private static String emit(String document, Map<String, String> headers)
            throws ClientGenerationException, FormatterException {
        return Formatter.format(ClientEmitter.emit(MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document)), URL,
                headers)));
    }

    private static Map<String, String> headers(String... namesAndValues) {
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            headers.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return headers;
    }

    private static String resource(String path) throws IOException {
        try (InputStream stream = ClientEmitterTest.class.getClassLoader().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
