/*
 *  Copyright (c) 2022, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
 *
 *  WSO2 Inc. licenses this file to you under the Apache License,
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

package io.ballerina.graphql.cmd;

/**
 * This class represents GraphQL command line tool related constants.
 */
public class Constants {

    // GraphQL command line tool messages
    public static final String MESSAGE_FOR_INVALID_FILE_EXTENSION = "File \"%s\" is not a supported input. " +
            "Provide a balGraphQL.toml file, a Ballerina service file (.bal), or a Ballerina package or module " +
            "directory.";
    public static final String MESSAGE_FOR_MISMATCH_MODE_AND_FILE_EXTENSION = "\"%s\" mode cannot be used with " +
            "\"%s\". The mode flag only applies to a balGraphQL.toml file.";
    public static final String MESSAGE_MISSING_SCHEMA_FILE = "Provided Schema file \"%s\" does not exist.";
    public static final String MESSAGE_CAN_NOT_READ_SCHEMA_FILE =
            "Provided Schema file \"%s\" is not allowed to be read";
    public static final String MESSAGE_FOR_INVALID_MODE =
            "\"%s\" is not a supported argument for mode flag. The mode flag argument should be either " +
                    "\"client\" or \"service\"";

    public static final String BAL_EXTENSION = ".bal";

    public static final String NEW_LINE = "\n";
}
