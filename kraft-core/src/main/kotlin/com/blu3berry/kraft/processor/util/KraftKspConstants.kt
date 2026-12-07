package com.blu3berry.kraft.processor.util

import com.blu3berry.kraft.config.FieldMapping
import com.blu3berry.kraft.config.KraftConverter
import com.blu3berry.kraft.config.KraftConverterDelegate
import com.blu3berry.kraft.config.MapConfig
import com.blu3berry.kraft.config.MapConstant
import com.blu3berry.kraft.config.MapEnum
import com.blu3berry.kraft.config.MapIgnoreField
import com.blu3berry.kraft.config.MapReverse
import com.blu3berry.kraft.config.MapUsing
import com.blu3berry.kraft.config.NestedMapping
import com.blu3berry.kraft.mapping.MapField
import com.blu3berry.kraft.mapping.MapFrom
import com.blu3berry.kraft.mapping.MapIgnore
import com.blu3berry.kraft.mapping.MapNested
import com.blu3berry.kraft.mapping.MapTo

object KraftKspConstants {
    // Annotation argument names
    const val ARG_CLASS            = "class"
    const val ARG_NAME             = "name"
    const val ARG_OTHER_NAME       = "counterPartName"
    const val ARG_SOURCE_NAME      = "sourceName"
    const val ARG_SOURCE           = "source"
    const val ARG_TARGET           = "target"
    const val ARG_DIRECTION        = "direction"
    const val ARG_FIELD_MAPPINGS   = "fieldMappings"
    const val ARG_NESTED_MAPPINGS  = "nestedMappings"
    const val ARG_IGNORED_MAPPINGS = "ignoredMappings"
    const val ARG_OBJECT           = "object"
    const val ARG_USE_GLOBAL_CONVERTERS = "useGlobalConverters"
    const val ARG_ALIAS_EMIT_MODE       = "aliasEmitMode"

    // Declared defaults of optional annotation arguments. KSP does not always surface
    // them (e.g. KMP metadata compilations), so Kraft applies them at the read site.
    // A jvmTest pins each constant to the annotation's real default.
    const val DEFAULT_MAP_USING_SOURCE                   = ""
    const val DEFAULT_MAP_USING_DIRECTION                = "AUTO"
    const val DEFAULT_MAP_IGNORE_FIELD_DIRECTION         = "BOTH"
    const val DEFAULT_MAP_CONFIG_ALIAS_EMIT_MODE         = "INHERIT"
    const val DEFAULT_MAP_ENUM_ALIAS_EMIT_MODE           = "INHERIT"
    const val DEFAULT_MAP_CONFIG_USE_GLOBAL_CONVERTERS   = true
    const val DEFAULT_MAP_NESTED_SOURCE_NAME             = ""
    const val DEFAULT_KRAFT_CONVERTER_DELEGATE_MODULE_ID = ""
    const val DEFAULT_MAP_CONSTANT_TARGET                = ""
    const val DEFAULT_MAP_CONSTANT_DIRECTION             = "AUTO"

    const val GENERATED_REGISTRY_PACKAGE = "kraft.generated.registry"

    // Annotation fully-qualified names
    val FQ_MAP_FROM         = MapFrom::class.qualifiedName!!
    val FQ_MAP_TO           = MapTo::class.qualifiedName!!
    val FQ_MAP_FIELD        = MapField::class.qualifiedName!!
    val FQ_MAP_NESTED       = MapNested::class.qualifiedName!!
    val FQ_MAP_IGNORE       = MapIgnore::class.qualifiedName!!
    val FQ_MAP_CONFIG       = MapConfig::class.qualifiedName!!
    val FQ_MAP_USING        = MapUsing::class.qualifiedName!!
    val FQ_MAP_CONSTANT     = MapConstant::class.qualifiedName!!
    val FQ_MAP_IGNORE_FIELD = MapIgnoreField::class.qualifiedName!!
    val FQ_FIELD_MAPPING    = FieldMapping::class.qualifiedName!!
    val FQ_NESTED_MAPPING   = NestedMapping::class.qualifiedName!!
    val FQ_MAP_ENUM         = MapEnum::class.qualifiedName!!
    val FQ_MAP_REVERSE      = MapReverse::class.qualifiedName!!
    val FQ_KRAFT_CONVERTER  = KraftConverter::class.qualifiedName!!
    val FQ_KRAFT_CONVERTER_DELEGATE = KraftConverterDelegate::class.qualifiedName!!

    // Processor option keys
    const val OPTION_FUNCTION_NAME_FORMAT = "kraft.functionNameFormat"
    const val OPTION_MODULE_ID            = "kraft.moduleId"
    const val OPTION_REPORT               = "kraft.report"
    const val OPTION_UNMAPPED_TARGETS     = "kraft.unmappedTargets"
    const val OPTION_NULL_COLLECTIONS     = "kraft.nullCollections"

    // Side-alias config (per-side keys: kraft.side.<slot>.<field>)
    const val OPTION_SIDE_PREFIX           = "kraft.side."
    const val OPTION_SIDE_FIELD_NAME       = "name"
    const val OPTION_SIDE_FIELD_PATTERN    = "packagePattern"
    const val OPTION_SIDE_FIELD_TEMPLATE   = "template"
    const val OPTION_SIDE_FIELD_EMIT_MODE  = "emitMode"
}
