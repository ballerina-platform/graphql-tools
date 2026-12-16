const BAL_GEN_country = "query country($code: ID!) {\n  country(code: $code) {\n    capital\n    name\n  }\n}";
const BAL_GEN_countries = "query countries($filter: CountryFilterInput) {\n  countries(filter: $filter) {\n    name\n    continent {\n      countries {\n        name\n      }\n    }\n  }\n}";
const BAL_GEN_combinedQuery = "query combinedQuery($code: ID!, $filter: CountryFilterInput) {\n  country(code: $code) {\n    name\n  }\n  countries(filter: $filter) {\n    name\n    continent {\n      countries {\n        continent {\n          name\n        }\n      }\n    }\n  }\n}";
const BAL_GEN_neighbouringCountries = "query neighbouringCountries {\n  countries(filter: {code : {eq : \"LK\"}}) {\n    name\n    continent {\n      countries {\n        name\n      }\n    }\n  }\n}";
