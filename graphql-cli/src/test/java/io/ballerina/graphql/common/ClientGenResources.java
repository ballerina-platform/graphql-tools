/*
 * Copyright (c) 2026 WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.graphql.common;

import io.ballerina.graphql.cmd.config.BalGraphqlConfig;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Paths to the client generation test resources in src/test/resources/specs.
 */
public final class ClientGenResources {
    private static final Path SPECS_DIR = Paths.get("src/test/resources", "specs").toAbsolutePath();
    private static final String CONFIGS_DIR = "configs";
    private static final String VALID_CONFIG = "valid";

    private ClientGenResources() {
    }

    public static Path clientConfig(String configName) {
        return SPECS_DIR.resolve(Paths.get(CONFIGS_DIR, configName, BalGraphqlConfig.FILE_NAME));
    }

    public static Path validClientConfig() {
        return clientConfig(VALID_CONFIG);
    }

    public static Path specFile(String fileName) {
        return SPECS_DIR.resolve(fileName);
    }
}
