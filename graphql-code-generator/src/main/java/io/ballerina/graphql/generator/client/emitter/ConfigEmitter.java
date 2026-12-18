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

/**
 * Writes the {@code config.bal} file of a client: the URL of the GraphQL service as a configurable value, so each
 * environment (e.g. development or production) sets its own URL in {@code Config.toml} without changing the code.
 */
public final class ConfigEmitter {

    private static final String SERVICE_URL = String.format("# The URL of the GraphQL service%n"
            + "configurable string serviceUrl = ?;%n");

    private ConfigEmitter() {
    }

    /**
     * Writes the config file for a client.
     *
     * @param model the client model
     * @return the file content
     */
    public static String emit(ClientModel model) {
        return SERVICE_URL;
    }
}
