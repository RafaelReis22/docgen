Write the architectural overview of the project "{{project}}" from the structure below.

Return JSON with exactly this key:
- "overview": 1 to 3 short paragraphs (separate paragraphs with a blank line) explaining the
  layered architecture, how a request flows from controllers to persistence, the main business
  capabilities exposed and the key business rules.

<code_context>
{{context}}
</code_context>

<business_rules>
{{rules}}
</business_rules>
