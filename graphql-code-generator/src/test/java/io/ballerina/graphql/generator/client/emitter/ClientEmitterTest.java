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
 * Tests writing the client file.
 */
public class ClientEmitterTest {

    private static final String CLIENT_NAME = "GraphqlClient";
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

    @Test(description = "Test writing the whole client file")
    public void testEmit() throws ClientGenerationException, FormatterException, IOException {
        Assert.assertEquals(emit("""
                query country($code: ID!) { country(code: $code) { name } }
                mutation addCountry($name: String!) { addCountry(name: $name) { code } }
                """), resource("clientGen/client/client.bal"));
    }

    @Test(description = "Test that the headers of the connection config are stored and sent with each request")
    public void testEmitHeaders() throws ClientGenerationException, FormatterException {
        String client = emit(COUNTRY_QUERY);

        Assert.assertTrue(client.contains("""
                    final graphql:Client graphqlClient;
                    final readonly & map<string|string[]> headers;
                """), client);
        Assert.assertTrue(client.contains("""
                    public isolated function init(string serviceUrl, ConnectionConfig config = {}) \
                returns graphql:ClientError? {
                        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));
                        self.headers = (config?.headers ?: {}).cloneReadOnly();
                    }
                """), client);
        Assert.assertTrue(client.contains("""
                        return self.graphqlClient->query(document, {"code": code}, headers = self.headers);
                """), client);
        Assert.assertTrue(client.contains("""
                    var {http1Settings, headers: _, ...otherSettings} = config;
                """), client);
    }

    @Test(description = "Test writing required parameters first, optional ones last and keywords quoted")
    public void testEmitParameters() throws ClientGenerationException, FormatterException {
        String client = emit("""
                query countries($filter: CountryFilter, $type: String, $code: ID!) {
                    countries(filter: $filter, type: $type) { name }
                    country(code: $code) { name }
                }
                """);

        Assert.assertTrue(client.contains("""
                    remote isolated function countries(string code, CountryFilter? filter = (), string? 'type = ()) \
                returns CountriesResponse|graphql:ClientError {
                """), client);
        Assert.assertTrue(client.contains("""
                        map<anydata> variables = {"code": code};
                        if filter !is () {
                            variables["filter"] = filter;
                        }
                        if 'type !is () {
                            variables["type"] = 'type;
                        }
                        return self.graphqlClient->query(document, variables, headers = self.headers);
                """), client);
    }

    @Test(description = "Test that optional variables are only sent when they are set")
    public void testEmitOnlyOptionalVariables() throws ClientGenerationException, FormatterException {
        String client = emit("query countries($filter: CountryFilter) { countries(filter: $filter) { name } }");

        Assert.assertTrue(client.contains("""
                        map<anydata> variables = {};
                        if filter !is () {
                            variables["filter"] = filter;
                        }
                        return self.graphqlClient->query(document, variables, headers = self.headers);
                """), client);
    }

    @Test(description = "Test writing a function without variables")
    public void testEmitWithoutVariables() throws ClientGenerationException, FormatterException {
        String client = emit("query countries { countries { name } }");

        Assert.assertTrue(client.contains("""
                    remote isolated function countries() returns CountriesResponse|graphql:ClientError {
                        string document = string `query countries {
                  countries {
                    name
                  }
                }`;
                        return self.graphqlClient->query(document, headers = self.headers);
                    }
                """), client);
    }

    @Test(description = "Test that backticks and interpolations in the document are escaped")
    public void testEmitEscapedDocument() throws ClientGenerationException, FormatterException {
        String client = emit("query country { country(code: \"a`b${c}\") { name } }");

        Assert.assertTrue(client.contains("""
                  country(code: "a${"`"}b${"${"}c}") {
                """), client);
    }

    private static String emit(String document) throws ClientGenerationException, FormatterException {
        return Formatter.format(ClientEmitter.emit(MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document)))));
    }

    private static String resource(String path) throws IOException {
        try (InputStream stream = ClientEmitterTest.class.getClassLoader().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
