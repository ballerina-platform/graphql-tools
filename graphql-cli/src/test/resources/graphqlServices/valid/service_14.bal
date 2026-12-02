// Copyright (c) 2026 WSO2 LLC. (http://www.wso2.org). All Rights Reserved.
//
// WSO2 LLC. licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
// http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.

import ballerina/graphql;
import ballerina/http;

listener graphql:Listener gql = new (9090);
listener http:Listener rest = new (9093);
configurable int port1 = 9092;

service /graphql on new graphql:Listener(9090) {
    resource function get literalPort() returns string => "9090";
}

service /graphql on new graphql:Listener(port1) {
    resource function get variablePort() returns string => "port1";
}

service /graphql on new graphql:Listener(rest) {
    resource function get httpListener() returns string => "rest";
}

service /graphql on gql {
    resource function get listenerVariable() returns string => "gql";
}

service /api on gql {
    resource function get api() returns string => "api";
}

service /named on new graphql:Listener(listenTo = 9095) {
    resource function get namedPort() returns string => "9095";
}

service /computed on new graphql:Listener(true ? 9096 : 9097) {
    resource function get computedPort() returns string => "computed";
}

service "/quoted" on new graphql:Listener(9100) {
    resource function get quotedPath() returns string => "quoted";
}

service /nested/path/v1 on new graphql:Listener(9101) {
    resource function get nestedPath() returns string => "nested";
}

// The base path has no letters or digits and the port has no name, so the file is named after this file.
service "/---" on new graphql:Listener(true ? 9102 : 9103) {
    resource function get symbolsPath() returns string => "---";
}

service /café on new graphql:Listener(9098) {
    resource function get accentedPath() returns string => "café";
}

service /книги on new graphql:Listener(9099) {
    resource function get cyrillicPath() returns string => "книги";
}
