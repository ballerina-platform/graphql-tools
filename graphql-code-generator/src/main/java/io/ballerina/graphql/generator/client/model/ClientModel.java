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

import io.ballerina.graphql.generator.common.model.EnumModel;
import io.ballerina.graphql.generator.common.model.InputTypeModel;

import java.util.List;

/**
 * Everything needed to generate one GraphQL client.
 *
 * @param clientName the name of the generated client class
 * @param endpoint   the endpoint the client connects to
 * @param auth       the authentication the client is generated with
 * @param operations the operations in the query documents, one remote function each
 * @param inputTypes the input types the operations use
 * @param enums      the enums the operations use
 */
public record ClientModel(String clientName, EndpointModel endpoint, AuthConfigModel auth,
                          List<OperationModel> operations, List<InputTypeModel> inputTypes, List<EnumModel> enums) {
}
