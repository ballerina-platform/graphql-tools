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

import java.util.List;

/**
 * A GraphQL operation from a query document, generated as a remote function of the client.
 *
 * @param name         the function name
 * @param kind         whether the operation is a query or a mutation
 * @param documentName the name of the constant that holds the document, e.g. {@code BAL_GEN_country}
 * @param document     the operation text sent to the GraphQL server
 * @param parameters   the function parameters, one for each operation variable
 * @param responseType the record the response is bound to
 */
public record OperationModel(String name, Kind kind, String documentName, String document,
                             List<ParameterModel> parameters, ResponseTypeModel responseType) {

    /**
     * The kinds of operation.
     */
    public enum Kind {
        QUERY,
        MUTATION
    }
}
