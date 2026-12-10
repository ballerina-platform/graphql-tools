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
 * A field selected in an operation.
 *
 * @param name      the field name
 * @param type      the field type
 * @param selection the fields selected inside this field; null if the field is a scalar or an enum
 * @param optional  whether the field may be left out of the response, e.g. because of {@code @include}
 */
public record ResponseFieldModel(String name, TypeModel type, ResponseTypeModel selection, boolean optional) {

    private static final boolean REQUIRED = false;

    public ResponseFieldModel(String name, TypeModel type, ResponseTypeModel selection) {
        this(name, type, selection, REQUIRED);
    }
}
