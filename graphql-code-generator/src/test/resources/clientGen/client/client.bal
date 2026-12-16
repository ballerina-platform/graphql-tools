import ballerina/graphql;

public isolated client class GraphqlClient {
    final graphql:Client graphqlClient;
    final readonly & map<string|string[]> headers;

    public isolated function init(string serviceUrl, ConnectionConfig config = {}) returns graphql:ClientError? {
        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));
        self.headers = (config?.headers ?: {}).cloneReadOnly();
    }

    remote isolated function country(string code) returns CountryResponse|graphql:ClientError {
        return self.graphqlClient->query(BAL_GEN_country, {"code": code}, headers = self.headers);
    }

    remote isolated function addCountry(string name) returns AddCountryResponse|graphql:ClientError {
        return self.graphqlClient->mutate(BAL_GEN_addCountry, {"name": name}, headers = self.headers);
    }
}

isolated function toClientConfiguration(ConnectionConfig config) returns graphql:ClientConfiguration {
    var {http1Settings, headers: _, ...otherSettings} = config;
    graphql:ClientConfiguration clientConfig = {...otherSettings};
    if http1Settings is ClientHttp1Settings {
        clientConfig.http1Settings = {...http1Settings};
    }
    return clientConfig;
}
