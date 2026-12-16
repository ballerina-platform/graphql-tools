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

    remote isolated function countries(CountryFilterInput? filter = ()) returns CountriesResponse|graphql:ClientError {
        return self.graphqlClient->query(BAL_GEN_countries, {"filter": filter}, headers = self.headers);
    }

    remote isolated function combinedQuery(string code, CountryFilterInput? filter = ()) returns CombinedQueryResponse|graphql:ClientError {
        return self.graphqlClient->query(BAL_GEN_combinedQuery, {"code": code, "filter": filter}, headers = self.headers);
    }

    remote isolated function neighbouringCountries() returns NeighbouringCountriesResponse|graphql:ClientError {
        return self.graphqlClient->query(BAL_GEN_neighbouringCountries, headers = self.headers);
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
