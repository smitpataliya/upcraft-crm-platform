package com.upcraft.crm.iam.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.media.Schema;

/**
 * Shapes the generated API description for the frontend. The description is switched off unless
 * {@code springdoc.api-docs.enabled=true}; this class only changes how it reads when it is on.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    private static final String REQUEST_SCHEMA_SUFFIX = "RequestDTO";
    private static final String NULL_TYPE_NAME = "null";

    /**
     * Marks every property of every response schema as required unless the field is declared nullable, so the
     * generated frontend types are exact (a field that is always sent is not typed as optional). Request schemas
     * keep the required list that comes from their validation rules.
     *
     * @return the customizer springdoc applies to the finished description
     */
    @Bean
    public OpenApiCustomizer requiredResponsePropertiesCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            openApi.getComponents().getSchemas().forEach((schemaName, schemaDefinition) -> {
                if (!schemaName.endsWith(REQUEST_SCHEMA_SUFFIX)) {
                    markNonNullablePropertiesRequired(schemaDefinition);
                }
            });
        };
    }

    /**
     * Sets the required list of one schema to every property that is not declared nullable.
     *
     * @param schemaDefinition the schema to change
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void markNonNullablePropertiesRequired(Schema schemaDefinition) {
        Map<String, Schema> propertyMap = schemaDefinition.getProperties();
        if (propertyMap == null || propertyMap.isEmpty()) {
            return;
        }
        propertyMap.replaceAll((propertyName, propertySchema) -> repairNullableReference(propertySchema));
        List<String> requiredPropertyNames = new ArrayList<>();
        propertyMap.forEach((propertyName, propertySchema) -> {
            if (!isNullable(propertySchema)) {
                requiredPropertyNames.add(propertyName);
            }
        });
        schemaDefinition.setRequired(requiredPropertyNames);
    }

    /**
     * Rewrites a nullable reference to another schema. The generator writes it as a schema that has both the
     * type "null" and a reference, which code generators read as "always null"; the correct form is a choice
     * between the referenced schema and null. Any other property is returned unchanged.
     *
     * @param propertySchema the property's schema
     * @return the same schema, or a "reference or null" choice when it was a nullable reference
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private Schema repairNullableReference(Schema propertySchema) {
        boolean isNullableReference = propertySchema.get$ref() != null && propertySchema.getTypes() != null
                && propertySchema.getTypes().contains(NULL_TYPE_NAME);
        if (!isNullableReference) {
            return propertySchema;
        }
        Schema referenceSchema = new Schema();
        referenceSchema.set$ref(propertySchema.get$ref());
        Schema nullSchema = new Schema();
        nullSchema.setTypes(Set.of(NULL_TYPE_NAME));
        Schema choiceSchema = new Schema();
        choiceSchema.setOneOf(List.of(referenceSchema, nullSchema));
        return choiceSchema;
    }

    /**
     * Tells whether a property may be sent as null, in any of the ways the description can say so.
     *
     * @param propertySchema the property's schema
     * @return true when the property is declared nullable
     */
    @SuppressWarnings("rawtypes")
    private boolean isNullable(Schema propertySchema) {
        return Boolean.TRUE.equals(propertySchema.getNullable())
                || (propertySchema.getTypes() != null && propertySchema.getTypes().contains(NULL_TYPE_NAME))
                || containsNullAlternative(propertySchema.getOneOf())
                || containsNullAlternative(propertySchema.getAnyOf());
    }

    /**
     * Tells whether a list of alternatives includes the "null" type.
     *
     * @param alternativeList the oneOf or anyOf list of a property, possibly null
     * @return true when one alternative is the null type
     */
    @SuppressWarnings("rawtypes")
    private boolean containsNullAlternative(List<Schema> alternativeList) {
        return alternativeList != null && alternativeList.stream()
                .anyMatch(alternative -> alternative.getTypes() != null
                        && alternative.getTypes().contains(NULL_TYPE_NAME));
    }
}
