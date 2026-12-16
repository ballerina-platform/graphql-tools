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
import io.ballerina.graphql.generator.client.model.OperationModel;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Writes the {@code documents.bal} file of a client: the GraphQL document of each operation as a constant, which
 * its remote function sends to the GraphQL server.
 */
public final class DocumentsEmitter {

    private static final String DOCUMENT_FORMAT = "const %s = \"%s\";%n";
    private static final Map<Character, String> ESCAPES = Map.of(
            '\\', "\\\\",
            '"', "\\\"",
            '\n', "\\n",
            '\r', "\\r",
            '\t', "\\t");

    private DocumentsEmitter() {
    }

    /**
     * Writes the documents file.
     *
     * @param model the client model
     * @return the file content
     */
    public static String emit(ClientModel model) {
        return model.operations().stream()
                .map(DocumentsEmitter::document)
                .collect(Collectors.joining());
    }

    private static String document(OperationModel operation) {
        return String.format(DOCUMENT_FORMAT, operation.documentName(), escape(operation.document()));
    }

    // The document is written as a string literal, so the characters that end or break it are escaped
    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder();
        for (char character : text.toCharArray()) {
            escaped.append(ESCAPES.getOrDefault(character, String.valueOf(character)));
        }
        return escaped.toString();
    }
}
