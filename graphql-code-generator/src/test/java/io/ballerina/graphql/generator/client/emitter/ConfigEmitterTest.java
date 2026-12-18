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

import io.ballerina.graphql.generator.client.model.ClientModel;
import org.ballerinalang.formatter.core.Formatter;
import org.ballerinalang.formatter.core.FormatterException;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Tests writing the config file of a client.
 */
public class ConfigEmitterTest {

    private static final String CLIENT_NAME = "GraphqlClient";

    @Test(description = "Test that the service URL has no default, so it must be set in Config.toml")
    public void testEmit() throws FormatterException {
        Assert.assertEquals(Formatter.format(ConfigEmitter.emit(
                new ClientModel(CLIENT_NAME, List.of(), List.of(), List.of()))), """
                # The URL of the GraphQL service
                configurable string serviceUrl = ?;
                """);
    }
}
