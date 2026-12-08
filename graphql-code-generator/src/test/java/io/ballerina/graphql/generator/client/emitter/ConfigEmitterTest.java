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

import io.ballerina.graphql.generator.client.model.AuthConfigModel;
import io.ballerina.graphql.generator.client.model.ClientModel;
import io.ballerina.graphql.generator.client.model.EndpointModel;
import org.ballerinalang.formatter.core.Formatter;
import org.ballerinalang.formatter.core.FormatterException;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Tests writing the config file of a client.
 */
public class ConfigEmitterTest {

    private static final String CLIENT_NAME = "GraphqlClient";
    private static final String URL = "http://localhost:9090/graphql";
    private static final String NO_URL = null;
    private static final List<String> NO_API_KEYS = List.of();
    private static final String SERVICE_URL = """
            # The URL of the GraphQL service
            configurable string serviceUrl = "http://localhost:9090/graphql";
            """;

    @DataProvider(name = "auth")
    public Object[][] auth() {
        return new Object[][]{
                {AuthConfigModel.Kind.NONE, NO_API_KEYS, SERVICE_URL},
                {AuthConfigModel.Kind.BASIC, NO_API_KEYS, SERVICE_URL + """

                        # The username for basic authentication
                        configurable string username = ?;

                        # The password for basic authentication
                        configurable string password = ?;
                        """},
                {AuthConfigModel.Kind.BEARER, NO_API_KEYS, SERVICE_URL + """

                        # The token for bearer token authentication
                        configurable string token = ?;
                        """},
                {AuthConfigModel.Kind.NONE, List.of("x-api-key"), SERVICE_URL + """

                        # The API keys sent as headers with each request
                        configurable ApiKeysConfig apiKeysConfig = ?;
                        """},
                {AuthConfigModel.Kind.BEARER, List.of("x-api-key"), SERVICE_URL + """

                        # The token for bearer token authentication
                        configurable string token = ?;

                        # The API keys sent as headers with each request
                        configurable ApiKeysConfig apiKeysConfig = ?;
                        """}
        };
    }

    @Test(description = "Test writing the configurable values for each kind of authentication", dataProvider = "auth")
    public void testEmit(AuthConfigModel.Kind kind, List<String> apiKeyHeaders, String expected)
            throws FormatterException {
        Assert.assertEquals(emit(URL, new AuthConfigModel(kind, apiKeyHeaders)), expected);
    }

    @Test(description = "Test that the service URL must be set in Config.toml when there is no endpoint")
    public void testEmitWithoutEndpoint() throws FormatterException {
        Assert.assertEquals(emit(NO_URL, new AuthConfigModel(AuthConfigModel.Kind.NONE, NO_API_KEYS)), """
                # The URL of the GraphQL service
                configurable string serviceUrl = ?;
                """);
    }

    @Test(description = "Test that quotes and backslashes in the endpoint are escaped")
    public void testEmitEscapedUrl() throws FormatterException {
        Assert.assertEquals(emit("http://localhost/a\"b\\c", new AuthConfigModel(AuthConfigModel.Kind.NONE,
                NO_API_KEYS)), """
                # The URL of the GraphQL service
                configurable string serviceUrl = "http://localhost/a\\"b\\\\c";
                """);
    }

    private static String emit(String url, AuthConfigModel auth) throws FormatterException {
        return Formatter.format(ConfigEmitter.emit(new ClientModel(CLIENT_NAME, new EndpointModel(url), auth,
                List.of(), List.of(), List.of())));
    }
}
