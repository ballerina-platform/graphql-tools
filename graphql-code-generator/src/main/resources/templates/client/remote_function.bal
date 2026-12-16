remote isolated function {{name}}({{parameters}}) returns {{responseType}}|graphql:ClientError {
    string document = string `{{document}}`;{{variables}}
    return self.graphqlClient->{{method}}({{arguments}});
}
