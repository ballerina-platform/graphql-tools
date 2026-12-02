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

type Config record {|
    int port;
|};

class Settings {
    function getPort() returns int => 9102;
}

configurable int port = 9090;
configurable Config config = {port: 9095};
configurable int 'from = 9100;
final Settings settings = new;

function getPort() returns int|error => 9097;

service /gql on new graphql:Listener(port) {
    resource function get variablePort() returns string => "port";
}

service /gql on new graphql:Listener(port + 1) {
    resource function get plusPort() returns string => "port + 1";
}

service /gql on new graphql:Listener(port - 1) {
    resource function get minusPort() returns string => "port - 1";
}

service /gql on new graphql:Listener(config.port) {
    resource function get fieldPort() returns string => "config.port";
}

service /gql on new graphql:Listener(check getPort()) {
    resource function get functionPort() returns string => "check getPort()";
}

service /gql on new graphql:Listener((9098)) {
    resource function get bracedPort() returns string => "(9098)";
}

service /multiplied on new graphql:Listener(port * 2) {
    resource function get multipliedPort() returns string => "port * 2";
}

service /escaped on new graphql:Listener('from) {
    resource function get escapedPort() returns string => "'from";
}

service /hex on new graphql:Listener(0x2385) {
    resource function get hexPort() returns string => "0x2385";
}

service /method on new graphql:Listener(settings.getPort()) {
    resource function get methodPort() returns string => "settings.getPort()";
}
