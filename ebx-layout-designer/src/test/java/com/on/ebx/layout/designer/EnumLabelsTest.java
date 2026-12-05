package com.on.ebx.layout.designer;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Locale;

import com.onwbp.base.text.Nomenclature;
import com.orchestranetworks.schema.SchemaNode;
import com.orchestranetworks.schema.info.SchemaFacetEnumeration;

/**
 * The labels of a static enumeration are given without a record (MCP layout_describe_table, a new form): before 1.34.2
 * the description had no value context, displayOccurrence gave nothing and every value showed its code.
 */
public final class EnumLabelsTest
{
	private static int failures;

	public static void main(final String[] pArgs)
	{
		final Locale en = Locale.forLanguageTag("en-US");
		final Locale fr = Locale.forLanguageTag("fr-FR");
		final Nomenclature<String> labels = new Nomenclature<String>();
		labels.addItemValue("CYL", new String[] { "Gas cylinder", "Bouteille de gaz" }, new Locale[] { en, fr });
		labels.addItemValue("DEWAR", new String[] { "Cryogenic vessel", "Récipient cryogénique" }, new Locale[] { en, fr });

		final SchemaNode staticNode = EnumLabelsTest.node(true, labels, "CODE-FROM-DISPLAY");
		check("static, no record, en", "Gas cylinder", ModelExport.valueLabel(staticNode, ModelExport.staticLabels(staticNode), "CYL", null, en));
		check("static, no record, fr", "Récipient cryogénique", ModelExport.valueLabel(staticNode, ModelExport.staticLabels(staticNode), "DEWAR", null, fr));
		check("static, unknown value", "BOX", ModelExport.valueLabel(staticNode, ModelExport.staticLabels(staticNode), "BOX", null, en));

		final SchemaNode dynamicNode = EnumLabelsTest.node(false, null, "shown by EBX");
		check("dynamic: no static labels", null, ModelExport.staticLabels(dynamicNode));
		check("dynamic, no record: the code", "X1", ModelExport.valueLabel(dynamicNode, null, "X1", null, en));

		final SchemaNode noFacet = EnumLabelsTest.node(null, null, null);
		check("no enumeration facet", null, ModelExport.staticLabels(noFacet));

		if (EnumLabelsTest.failures > 0)
		{
			System.out.println("EnumLabelsTest: " + EnumLabelsTest.failures + " failure(s)");
			System.exit(1);
		}
		System.out.println("EnumLabelsTest: 6 checks ok");
	}

	private static SchemaNode node(final Boolean pStatic, final Nomenclature<String> pLabels, final String pDisplay)
	{
		final SchemaFacetEnumeration facet = pStatic == null ? null
			: (SchemaFacetEnumeration) Proxy.newProxyInstance(EnumLabelsTest.class.getClassLoader(),
				new Class<?>[] { SchemaFacetEnumeration.class }, (p, m, a) -> {
					switch (m.getName())
					{
					case "isEnumerationStatic":
						return pStatic;
					case "getNomenclature":
						return pLabels;
					case "getValues":
						return Arrays.asList("CYL", "DEWAR");
					default:
						return null;
					}
				});
		return (SchemaNode) Proxy.newProxyInstance(EnumLabelsTest.class.getClassLoader(), new Class<?>[] { SchemaNode.class },
			(p, m, a) -> {
				switch (m.getName())
				{
				case "getFacetEnumeration":
					return facet;
				case "displayOccurrence":
					if (a[2] == null)
					{
						throw new IllegalArgumentException("no value context");
					}
					return pDisplay;
				default:
					return null;
				}
			});
	}

	private static void check(final String pWhat, final Object pExpected, final Object pActual)
	{
		final boolean ok = pExpected == null ? pActual == null : pExpected.equals(pActual);
		if (!ok)
		{
			EnumLabelsTest.failures++;
			System.out.println("FAIL " + pWhat + ": expected " + pExpected + ", got " + pActual);
		}
	}
}
