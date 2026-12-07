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

package io.ballerina.graphql.generator.introspection;

import io.ballerina.graphql.common.MockGraphqlServer;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.util.Map;

/**
 * This class is used to test the functionality of the GraphQL introspector.
 */
public class IntrospectorTest {

    private static final String SDL = "type Query {\n  country(code: ID!): Country\n}\n\n"
            + "type Country {\n  code: ID!\n  name: String!\n}\n";
    private static final String ERROR_MESSAGE = "Failed to retrieve SDL. Please provide a valid GraphQL endpoint "
            + "with relevant headers or a local SDL file path.";

    private MockGraphqlServer server;

    @BeforeClass
    public void startServer() throws IOException {
        server = new MockGraphqlServer()
                .respondWithIntrospection("/graphql", SDL)
                .respond("/error", 500, "Internal Server Error");
    }

    @AfterClass
    public void stopServer() {
        server.close();
    }

    @Test(description = "Test successful introspection")
    public void testGetIntrospectionResult() throws IntrospectionException {
        Map<String, Object> result = Introspector.getInstance().getIntrospectionResult(server.url("/graphql"),
                (Map<String, String>) null);
        Assert.assertTrue(result.containsKey("__schema"), result.toString());
    }

    @Test(description = "Test that the given headers are sent with the introspection request")
    public void testGetIntrospectionResultSendsHeaders() throws IntrospectionException {
        server.clearLastRequest();
        Introspector.getInstance().getIntrospectionResult(server.url("/graphql"),
                Map.of("Header1", "Header1Value", "Header2", "Header2Value"));
        Assert.assertEquals(server.lastRequestHeader("Header1"), "Header1Value");
        Assert.assertEquals(server.lastRequestHeader("Header2"), "Header2Value");
    }

    @Test(description = "Test introspection with empty headers")
    public void testGetIntrospectionResultWithEmptyHeaders() throws IntrospectionException {
        Map<String, Object> result = Introspector.getInstance().getIntrospectionResult(server.url("/graphql"),
                Map.of());
        Assert.assertTrue(result.containsKey("__schema"), result.toString());
    }

    @Test(description = "Test introspection of an endpoint that responds with a non-200 status")
    public void testGetIntrospectionResultWithErrorStatus() {
        try {
            Introspector.getInstance().getIntrospectionResult(server.url("/error"), (Map<String, String>) null);
            Assert.fail("Expected an IntrospectionException");
        } catch (IntrospectionException e) {
            Assert.assertEquals(e.getMessage(), ERROR_MESSAGE);
        }
    }
}
