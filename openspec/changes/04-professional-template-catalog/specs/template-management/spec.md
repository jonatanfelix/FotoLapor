# Spec Delta: template-management

## ADDED Requirements

### Requirement: R17 Visual template discovery

The template library SHALL offer clear preview thumbnails of the actual template structure, grouped by purpose, with search and access to personal templates; the user SHALL be able to choose a built-in without entering an editor.

#### Scenario: R17-S01 Find a maintenance template
- **WHEN** a new user searches or browses by work purpose
- **THEN** the matching template displays a representative sample and a clear Use action

#### Scenario: R17-S02 Sample not report
- **WHEN** the user previews a template
- **THEN** dummy values are clearly labeled and are not saved into a real report

### Requirement: R19 Revisions for redesigned templates

The library SHALL publish redesigned templates as new content revisions without replacing the definition or renderer semantics required by older reports. Existing custom entitlement, archived revisions and import behavior SHALL be preserved.

#### Scenario: R19-S01 Catalog update
- **WHEN** an existing report pins built-in revision 2 and revision 3 becomes available
- **THEN** the old report resolves revision 2 while a newly created report can select revision 3

#### Scenario: R19-S02 Custom limit
- **WHEN** a Free user with three saved custom identities chooses a new built-in
- **THEN** the built-in is usable without consuming a slot
