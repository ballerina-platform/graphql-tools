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

package io.ballerina.graphql.generator.common.emitter;

import java.util.Map;

/**
 * Writes text as a Ballerina string literal, escaping the characters that would end or break it.
 */
public final class StringLiteral {

    private static final String QUOTE = "\"";
    private static final Map<Character, String> ESCAPES = Map.of(
            '\\', "\\\\",
            '"', "\\\"",
            '\n', "\\n",
            '\r', "\\r",
            '\t', "\\t");

    private StringLiteral() {
    }

    /**
     * Writes the text as a string literal, e.g. {@code say "hi"} gives {@code "say \"hi\""}.
     *
     * @param text the text
     * @return the string literal
     */
    public static String of(String text) {
        StringBuilder literal = new StringBuilder(QUOTE);
        for (char character : text.toCharArray()) {
            literal.append(ESCAPES.getOrDefault(character, String.valueOf(character)));
        }
        return literal.append(QUOTE).toString();
    }
}
