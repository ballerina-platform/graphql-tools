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

package io.ballerina.graphql.generator.client.mapper;

import graphql.parser.Parser;
import graphql.schema.GraphQLSchema;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.UnExecutableSchemaGenerator;
import io.ballerina.graphql.generator.client.exception.ClientGenerationException;
import io.ballerina.graphql.generator.client.model.ClientModel;
import io.ballerina.graphql.generator.client.model.OperationModel;
import io.ballerina.graphql.generator.client.model.ParameterModel;
import io.ballerina.graphql.generator.client.model.ResponseFieldModel;
import io.ballerina.graphql.generator.client.model.ResponseTypeModel;
import io.ballerina.graphql.generator.common.model.EnumModel;
import io.ballerina.graphql.generator.common.model.InputTypeModel;
import io.ballerina.graphql.generator.common.model.TypeModel;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Tests building the client model from a schema and query documents.
 */
public class ClientModelMapperTest {

    private static final boolean NULLABLE = true;
    private static final boolean NON_NULL = false;
    private static final boolean ID = true;
    private static final boolean OPTIONAL = true;
    private static final String CLIENT_NAME = "GraphqlClient";
    private static final String NO_DEFAULT_VALUE = null;

    private static final String SCHEMA = """
            scalar DateTime

            type Query {
                country(code: ID!): Country
                countries(filter: CountryFilter, first: Int): [Country!]!
                node(id: ID!): Node
                search(text: String!): SearchResult
                type: String
                ranked(filter: CountryResponse, order: RankedResponse, config: ConnectionConfig,
                    client: GraphqlClient): String
            }

            type Mutation {
                addCountry(input: CountryInput!): Country!
            }

            type Subscription {
                countryAdded: Country
            }

            interface Node {
                id: ID!
            }

            type Country implements Node {
                id: ID!
                name: String!
                capital: String
                continent: Continent!
                updated: DateTime
                status: Status
            }

            type Continent {
                name: String!
                countries: [Country!]!
            }

            union SearchResult = Country | Continent

            enum Status {
                ACTIVE
                INACTIVE
            }

            enum Unused {
                A
            }

            input CountryFilter {
                name: String
                continent: ContinentFilter
            }

            input ContinentFilter {
                name: String!
            }

            input CountryInput {
                name: String!
            }

            input UnusedInput {
                a: Int
            }

            input CountryResponse {
                name: String
            }

            enum RankedResponse {
                ASC
            }

            enum ConnectionConfig {
                DEFAULT
            }

            input GraphqlClient {
                name: String
            }
            """;
    private static final ClientModelMapper MAPPER = new ClientModelMapper(schema(SCHEMA));

    @Test(description = "Test mapping a query to a remote function with its parameters and response record")
    public void testQuery() throws ClientGenerationException {
        OperationModel operation = operation("""
                query country($code: ID!) {
                    country(code: $code) {
                        name
                        capital
                    }
                }
                """);
        Assert.assertEquals(operation, new OperationModel("country", OperationModel.Kind.QUERY, "BAL_GEN_country", """
                query country($code: ID!) {
                  country(code: $code) {
                    name
                    capital
                  }
                }""",
                List.of(new ParameterModel("code", "code", TypeModel.named("string", NON_NULL, ID),
                        NO_DEFAULT_VALUE)),
                new ResponseTypeModel("CountryResponse", List.of(
                        new ResponseFieldModel("country", TypeModel.named("Country", NULLABLE),
                                new ResponseTypeModel(null, List.of(
                                        new ResponseFieldModel("name", TypeModel.named("string", NON_NULL), null),
                                        new ResponseFieldModel("capital", TypeModel.named("string", NULLABLE),
                                                null))))))));
    }

    @Test(description = "Test mapping a mutation")
    public void testMutation() throws ClientGenerationException {
        OperationModel operation = operation("""
                mutation addCountry($input: CountryInput!) {
                    addCountry(input: $input) {
                        id
                    }
                }
                """);
        Assert.assertEquals(operation.kind(), OperationModel.Kind.MUTATION);
        Assert.assertEquals(operation.parameters(),
                List.of(new ParameterModel("input", "input", TypeModel.named("CountryInput", NON_NULL),
                        NO_DEFAULT_VALUE)));
        Assert.assertEquals(operation.responseType().name(), "AddCountryResponse");
    }

    @Test(description = "Test that required parameters come before optional ones, each in document order")
    public void testParameterOrder() throws ClientGenerationException {
        OperationModel operation = operation("""
                query countries($filter: CountryFilter, $code: ID!, $first: Int, $ids: [ID!]!) {
                    countries(filter: $filter, first: $first) {
                        name
                    }
                    country(code: $code) {
                        name
                    }
                }
                """);
        Assert.assertEquals(operation.parameters().stream().map(ParameterModel::name).toList(),
                List.of("code", "ids", "filter", "first"));
    }

    @Test(description = "Test that a variable's default value becomes the parameter default and keeps its type")
    public void testVariableWithDefaultValue() throws ClientGenerationException {
        OperationModel operation = operation("""
                query countries($first: Int! = 10, $code: ID!, $filter: CountryFilter = {name: "LK"}) {
                    countries(filter: $filter, first: $first) {
                        name
                    }
                    country(code: $code) {
                        name
                    }
                }
                """);
        Assert.assertEquals(operation.parameters(), List.of(
                new ParameterModel("code", "code", TypeModel.named("string", NON_NULL, ID), NO_DEFAULT_VALUE),
                new ParameterModel("first", "first", TypeModel.named("int", NON_NULL), "10"),
                new ParameterModel("filter", "filter", TypeModel.named("CountryFilter", NULLABLE),
                        "{name: \"LK\"}")));
    }

    @Test(description = "Test mapping nested selections, aliases, __typename and custom scalars")
    public void testResponseFields() throws ClientGenerationException {
        OperationModel operation = operation("""
                query countries {
                    countries {
                        __typename
                        title: name
                        updated
                        continent {
                            name
                        }
                    }
                }
                """);
        ResponseFieldModel countries = operation.responseType().fields().get(0);
        Assert.assertEquals(countries.type(), TypeModel.list(TypeModel.named("Country", NON_NULL), NON_NULL));
        Assert.assertEquals(countries.selection().fields(), List.of(
                new ResponseFieldModel("__typename", TypeModel.named("string", NON_NULL), null),
                new ResponseFieldModel("title", TypeModel.named("string", NON_NULL), null),
                new ResponseFieldModel("updated", TypeModel.named("anydata", NULLABLE), null),
                new ResponseFieldModel("continent", TypeModel.named("Continent", NON_NULL),
                        new ResponseTypeModel(null, List.of(
                                new ResponseFieldModel("name", TypeModel.named("string", NON_NULL), null))))));
    }

    @Test(description = "Test that keyword names are escaped")
    public void testKeywordNames() throws ClientGenerationException {
        OperationModel operation = operation("""
                query type {
                    type
                }
                """);
        Assert.assertEquals(operation.name(), "'type");
        Assert.assertEquals(operation.responseType(), new ResponseTypeModel("TypeResponse", List.of(
                new ResponseFieldModel("'type", TypeModel.named("string", NULLABLE), null))));
    }

    @Test(description = "Test that the fields of named fragments are added and the fragments are sent")
    public void testFragments() throws ClientGenerationException {
        OperationModel operation = operation("""
                query country($code: ID!) {
                    country(code: $code) {
                        ...CountryFields
                        continent {
                            name
                        }
                    }
                }

                fragment CountryFields on Country {
                    name
                    continent {
                        countries {
                            id
                        }
                    }
                    ...NodeFields
                }

                fragment NodeFields on Node {
                    id
                }
                """);
        Assert.assertEquals(operation.responseType().fields().get(0).selection().fields(), List.of(
                new ResponseFieldModel("name", TypeModel.named("string", NON_NULL), null),
                new ResponseFieldModel("continent", TypeModel.named("Continent", NON_NULL),
                        new ResponseTypeModel(null, List.of(
                                new ResponseFieldModel("countries",
                                        TypeModel.list(TypeModel.named("Country", NON_NULL), NON_NULL),
                                        new ResponseTypeModel(null, List.of(new ResponseFieldModel("id",
                                                TypeModel.named("string", NON_NULL, ID), null)))),
                                new ResponseFieldModel("name", TypeModel.named("string", NON_NULL), null)))),
                new ResponseFieldModel("id", TypeModel.named("string", NON_NULL, ID), null)));
        Assert.assertTrue(operation.document().endsWith("""
                fragment CountryFields on Country {
                  name
                  continent {
                    countries {
                      id
                    }
                  }
                  ...NodeFields
                }
                fragment NodeFields on Node {
                  id
                }"""), operation.document());
    }

    @Test(description = "Test that only the input types and enums the operations use are mapped")
    public void testUsedTypes() throws ClientGenerationException {
        ClientModel client = map("""
                query countries($filter: CountryFilter) {
                    countries(filter: $filter) {
                        status
                    }
                }
                """);
        Assert.assertEquals(client.inputTypes().stream().map(InputTypeModel::name).toList(),
                List.of("CountryFilter", "ContinentFilter"));
        Assert.assertEquals(client.enums().stream().map(EnumModel::name).toList(), List.of("Status"));
    }

    @Test(description = "Test that fields under @include or @skip are optional")
    public void testConditionalFields() throws ClientGenerationException {
        OperationModel operation = operation("""
                query country($code: ID!, $full: Boolean!) {
                    country(code: $code) {
                        id
                        name @include(if: $full)
                        capital @skip(if: $full)
                        ...ContinentFields @include(if: $full)
                        ... @skip(if: $full) {
                            status
                        }
                        id @include(if: $full)
                    }
                }

                fragment ContinentFields on Country {
                    continent {
                        name
                    }
                }
                """);
        Assert.assertEquals(operation.responseType().fields().get(0).selection().fields(), List.of(
                new ResponseFieldModel("id", TypeModel.named("string", NON_NULL, ID), null),
                new ResponseFieldModel("name", TypeModel.named("string", NON_NULL), null, OPTIONAL),
                new ResponseFieldModel("capital", TypeModel.named("string", NULLABLE), null, OPTIONAL),
                new ResponseFieldModel("continent", TypeModel.named("Continent", NON_NULL),
                        new ResponseTypeModel(null, List.of(
                                new ResponseFieldModel("name", TypeModel.named("string", NON_NULL), null))),
                        OPTIONAL),
                new ResponseFieldModel("status", TypeModel.named("Status", NULLABLE), null, OPTIONAL)));
    }

    @Test(description = "Test that the operations of every document are mapped in order")
    public void testDocuments() throws ClientGenerationException {
        ClientModel client = MAPPER.map(CLIENT_NAME, List.of(
                Parser.parse("query country($code: ID!) { country(code: $code) { name } }"),
                Parser.parse("query countries { countries { name } }")));
        Assert.assertEquals(client.clientName(), CLIENT_NAME);
        Assert.assertEquals(client.operations().stream().map(OperationModel::name).toList(),
                List.of("country", "countries"));
    }

    @DataProvider(name = "unsupportedDocuments")
    public Object[][] unsupportedDocuments() {
        return new Object[][]{
                {"{ type }", "Every operation needs a name, as the name is used for its client function."},
                {"query init { type }", "Operation \"init\" can't be a client function, as the client already has "
                        + "an init function. Rename the operation."},
                {"query type { type } query type { type }", "Operation \"type\" is defined more than once."},
                {"query country { type } query Country { type }",
                        "Operation \"Country\" can't be a client function, as its response type \"CountryResponse\" "
                                + "is also the name of operation \"country\". Rename the operation."},
                {"query country($filter: CountryResponse) { ranked(filter: $filter) }",
                        "Operation \"country\" can't be a client function, as its response type \"CountryResponse\" "
                                + "is also the name of input type \"CountryResponse\". Rename the operation."},
                {"query ranked($order: RankedResponse) { ranked(order: $order) }",
                        "Operation \"ranked\" can't be a client function, as its response type \"RankedResponse\" "
                                + "is also the name of enum \"RankedResponse\". Rename the operation."},
                {"query ranked($config: ConnectionConfig) { ranked(config: $config) }",
                        "Schema type \"ConnectionConfig\" can't be used, as the client already has a type of that "
                                + "name."},
                {"query ranked($client: GraphqlClient) { ranked(client: $client) }",
                        "Schema type \"GraphqlClient\" can't be used, as the client already has a type of that "
                                + "name."},
                {"subscription countryAdded { countryAdded { name } }",
                        "Subscription \"countryAdded\" is not supported yet."},
                {"query node { node(id: \"1\") { ... on Country { name } } }",
                        "Selecting fields of \"Country\" inside \"Node\" is not supported yet."},
                {"query search { search(text: \"a\") { __typename } }",
                        "Selecting fields of \"SearchResult\" inside \"Query\" is not supported yet."},
                {"query country { country(code: \"1\") { population } }",
                        "Field \"population\" is not defined on type \"Country\"."},
                {"query country { country(code: \"1\") { ...Missing } }", "Fragment \"Missing\" is not defined."},
                {"query country($code: Code!) { country(code: $code) { name } }",
                        "Type \"Code\" is not defined in the schema."}
        };
    }

    @Test(description = "Test that operations that cannot be generated are reported",
            dataProvider = "unsupportedDocuments")
    public void testUnsupportedDocuments(String document, String expectedMessage) {
        ClientGenerationException error = Assert.expectThrows(ClientGenerationException.class,
                () -> MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document))));
        Assert.assertEquals(error.getMessage(), expectedMessage);
    }

    @Test(description = "Test that a mutation against a schema without a mutation type is reported")
    public void testMissingMutationType() {
        ClientModelMapper mapper = new ClientModelMapper(schema("type Query { a: Int }"));
        ClientGenerationException error = Assert.expectThrows(ClientGenerationException.class,
                () -> mapper.map(CLIENT_NAME, List.of(Parser.parse("mutation add { a }"))));
        Assert.assertEquals(error.getMessage(),
                "Operation \"add\" is a mutation, but the schema has no mutation type.");
    }

    private static ClientModel map(String document) throws ClientGenerationException {
        return MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document)));
    }

    private static OperationModel operation(String document) throws ClientGenerationException {
        return map(document).operations().get(0);
    }

    private static GraphQLSchema schema(String sdl) {
        return UnExecutableSchemaGenerator.makeUnExecutableSchema(new SchemaParser().parse(sdl));
    }
}
