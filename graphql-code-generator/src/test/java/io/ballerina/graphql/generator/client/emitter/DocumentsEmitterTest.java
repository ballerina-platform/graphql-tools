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

import java.util.List;

/**
 * Tests writing the documents file.
 */
public class DocumentsEmitterTest {

    private static final String CLIENT_NAME = "GraphqlClient";
    private static final ClientModelMapper MAPPER = new ClientModelMapper(UnExecutableSchemaGenerator
            .makeUnExecutableSchema(new SchemaParser().parse("""
                    type Query {
                        country(code: ID!): Country
                    }

                    type Mutation {
                        addCountry(name: String!): Country!
                    }

                    type Country {
                        code: ID!
                        name: String!
                    }
                    """)));

    @Test(description = "Test writing each operation's document as a constant")
    public void testEmit() throws ClientGenerationException, FormatterException {
        Assert.assertEquals(emit("""
                query country($code: ID!) { country(code: $code) { name } }
                mutation addCountry($name: String!) { addCountry(name: $name) { code } }
                """), """
                const BAL_GEN_country = "query country($code: ID!) {\\n  country(code: $code) {\\n    name\\n  }\\n}";
                const BAL_GEN_addCountry = "mutation addCountry($name: String!) {\\n  addCountry(name: $name) {\\n    \
                code\\n  }\\n}";
                """);
    }

    @Test(description = "Test that quotes and backslashes are escaped, and backticks and interpolations are kept")
    public void testEmitEscapedDocument() throws ClientGenerationException, FormatterException {
        String documents = emit("query country { country(code: \"a\\\"b\\\\c`d${e}\") { name } }");

        Assert.assertTrue(documents.contains("country(code: \\\"a\\\\\\\"b\\\\\\\\c`d${e}\\\")"), documents);
    }

    private static String emit(String document) throws ClientGenerationException, FormatterException {
        return Formatter.format(DocumentsEmitter.emit(MAPPER.map(CLIENT_NAME, List.of(Parser.parse(document)))));
    }
}
