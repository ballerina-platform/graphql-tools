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

package io.ballerina.graphql.generator.client.model;

import io.ballerina.graphql.generator.common.model.TypeModel;

/**
 * A remote function parameter, created from an operation variable.
 *
 * @param name         the Ballerina parameter name
 * @param variableName the GraphQL variable name, without the {@code $}
 * @param type         the parameter type
 * @param defaultValue the variable's default value as a Ballerina literal, e.g. {@code 10}; null if it has none
 */
public record ParameterModel(String name, String variableName, TypeModel type, String defaultValue) {
}
