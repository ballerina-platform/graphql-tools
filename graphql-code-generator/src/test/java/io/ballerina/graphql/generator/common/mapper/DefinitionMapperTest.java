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

package io.ballerina.graphql.generator.common.mapper;

import graphql.language.Argument;
import graphql.language.ArrayValue;
import graphql.language.BooleanValue;
import graphql.language.EnumValue;
import graphql.language.NullValue;
import graphql.language.ObjectField;
import graphql.language.ObjectValue;
import graphql.language.StringValue;
import graphql.schema.GraphQLEnumType;
import graphql.schema.GraphQLInputObjectType;
import graphql.schema.GraphQLSchema;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.UnExecutableSchemaGenerator;
import io.ballerina.graphql.generator.common.model.EnumModel;
import io.ballerina.graphql.generator.common.model.EnumValueModel;
import io.ballerina.graphql.generator.common.model.FieldModel;
import io.ballerina.graphql.generator.common.model.InputTypeModel;
import io.ballerina.graphql.generator.common.model.TypeModel;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Tests mapping the GraphQL input types, enums and default values shared by service and client generation.
 */
public class DefinitionMapperTest {

    private static final boolean NULLABLE = true;
    private static final boolean NON_NULL = false;

    private static final String SCHEMA = """
            type Query {
                books(filter: BookFilter): [String]
            }

            "Filters books."
            input BookFilter {
                title: String!
                "The maximum number of books."
                limit: Int = 10
                genre: Genre = FICTION
                tags: [String] = ["new"]
                old: Boolean @deprecated(reason: "Use genre.")
            }

            "A book genre."
            enum Genre {
                FICTION
                "Not made up."
                NON_FICTION
                POEM @deprecated(reason: "Use FICTION.")
            }
            """;
    private static final GraphQLSchema GRAPHQL_SCHEMA =
            UnExecutableSchemaGenerator.makeUnExecutableSchema(new SchemaParser().parse(SCHEMA));

    @Test(description = "Test mapping an input type with the given field types")
    public void testInputType() {
        GraphQLInputObjectType filter = (GraphQLInputObjectType) GRAPHQL_SCHEMA.getType("BookFilter");
        InputTypeModel inputType = DefinitionMapper.inputType(filter, field -> TypeMapper.map(field.getType()));
        Assert.assertEquals(inputType, new InputTypeModel("BookFilter", List.of(
                new FieldModel("title", TypeModel.named("string", NON_NULL), null, null, null),
                new FieldModel("'limit", TypeModel.named("int", NULLABLE), "10", "The maximum number of books.",
                        null),
                new FieldModel("genre", TypeModel.named("Genre", NULLABLE), "FICTION", null, null),
                new FieldModel("tags", TypeModel.list(TypeModel.named("string", NULLABLE), NULLABLE), "[\"new\"]",
                        null, null),
                new FieldModel("old", TypeModel.named("boolean", NULLABLE), null, null, "Use genre.")),
                "Filters books."));
    }

    @Test(description = "Test mapping an enum")
    public void testEnumType() {
        EnumModel genre = DefinitionMapper.enumType((GraphQLEnumType) GRAPHQL_SCHEMA.getType("Genre"));
        Assert.assertEquals(genre, new EnumModel("Genre", List.of(
                new EnumValueModel("FICTION", null, null),
                new EnumValueModel("NON_FICTION", "Not made up.", null),
                new EnumValueModel("POEM", null, "Use FICTION.")),
                "A book genre."));
    }

    @Test(description = "Test mapping default values to Ballerina literals")
    public void testLiteral() {
        Assert.assertEquals(DefinitionMapper.literal(new StringValue("a")), "\"a\"");
        Assert.assertEquals(DefinitionMapper.literal(new StringValue("say \"hi\" C:\\tmp\n\r\t")),
                "\"say \\\"hi\\\" C:\\\\tmp\\n\\r\\t\"");
        Assert.assertEquals(DefinitionMapper.literal(new BooleanValue(true)), "true");
        Assert.assertEquals(DefinitionMapper.literal(new EnumValue("type")), "'type");
        Assert.assertEquals(DefinitionMapper.literal(NullValue.of()), "()");
        Assert.assertEquals(DefinitionMapper.literal(new ArrayValue(List.of(new StringValue("a"), NullValue.of()))),
                "[\"a\", ()]");
        Assert.assertEquals(DefinitionMapper.literal(new ObjectValue(List.of(
                new ObjectField("title", new StringValue("a")), new ObjectField("limit", NullValue.of())))),
                "{title: \"a\", 'limit: ()}");
    }

    @Test(description = "Test that an unsupported default value is reported")
    public void testUnsupportedLiteral() {
        Argument argument = new Argument("a", new StringValue("b"));
        IllegalArgumentException error = Assert.expectThrows(IllegalArgumentException.class,
                () -> DefinitionMapper.literal(argument));
        Assert.assertEquals(error.getMessage(), "Default value \"" + argument + "\" is not supported.");
    }
}
