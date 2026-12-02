# Home pages (1.31.0; *My tasks*, *Start a request*, *Recent activity*, *Due dates*, *Chart*, *Suspects to decide*, *Records on a map*, *Search*, blocks of other modules 1.32.0)

A home page is a page built by drag and drop from a catalogue of components, with the look of the forms the designer
draws: texts, images, photos, banners, shortcuts, external content, records of a table, data quality indicators and the
workflow tasks waiting for the user, read live from EBX. It is shown by the service **Home page** (`ebx-layout-designer@HomePage`), meant for a perspective action.

## Putting a page in a perspective

Add an action to the perspective's menu:

| Setting | Value |
|---|---|
| Service | `[ebx-layout-designer] Home page` (`ebx-layout-designer@HomePage`) |
| Dataspace | any dataspace the users can open (`Reference`): the page does not depend on it |
| Parameter `hpPage` | the code of the page; empty: the page marked *default*, else the first one |

Every user who can open the action sees the page. Administrators, and the page's *editor roles*, get **Edit the page**:
the builder opens in place. Creating, deleting a page and choosing the default one are for administrators.

## The builder

- **Palette**: the components, by group (highlights, EBX data, texts, images and media, navigation). Drag one onto the
  page — into a column, between two rows, or onto *+ Row* — or click it to add it under the selection.
- **Canvas**: the page itself, in *Design* (selection, drag and drop, bin) or *Preview*, at a desktop, tablet or phone
  width. Rows have 1 to 4 columns with proportions; they rearrange by the width the page really has (container
  queries): 3 and 4 columns become 2 under 1,100 px, everything stacks under 760 px.
- **Inspector**: the selected component (its settings, then *Appearance*: frame, title, colour, alignment, spacing,
  background, height; and *Audience*: visible for roles, hidden on mobile), the selected row, or the page.
- **Refresh the data**: the EBX data of the page as it stands in the builder, read again on the server, not saved.

Texts take a small Markdown (`**bold**`, `*italic*`, `[link](https://…)`, `-` lists, `#` headings) and variables:
`{hello}` (good morning / good evening in the user's language), `{user}`, `{firstName}`, `{login}`, `{date}`. Every text
exists in each locale of the instance.

## Components

| Group | Component | Settings |
|---|---|---|
| Highlights | Banner | eyebrow, title, subtitle, background colour or image with a veil, logo (above the title, left of the text or in the corner; height; white plate), buttons |
| | Key figures | value, label, detail, colour, link; or the **record count** of an EBX table (with a filter) |
| | News | date, title, text, thumbnail, link |
| EBX data | Table records | dataspace › dataset › table, XPath filter, a **published view** (its columns and sort) or chosen columns and sort, rows, table / list / cards, total in the title, *See all* (table or any address), open the record on click |
| | Quality indicators | dataspace › dataset › table, filter, fields whose completeness is measured, breakdown by a field (donut or bars), EBX validation (records in error, errors, warnings), "good" and "watch" thresholds |
| | My tasks | the workflow tasks waiting for the user: all, taken by me, or offered to my roles; some workflows only; oldest or newest first (late ones always on top); rows; counters on top; request name; total in the title; link to the inbox; text when nothing waits. See [My tasks](#my-tasks) |
| | Start a request | buttons that launch a published workflow as the user who clicks; the first task opens when it is theirs. See [Start a request](#start-a-request) |
| | Recent activity | the records of a table created or changed in the last days, by anyone or by me, newest first, with who and when |
| | Due dates | the records whose date field falls in the next days, late ones on top and counted |
| | Chart | the number of records by value of a field (bars or donut), or by month of a date field or of the creation date (columns) |
| | Suspects to decide | the number of suspect pairs Match and Merge left on a table, a click opens them |
| | Records on a map | the records of a table on an OpenStreetMap map, by their latitude and longitude fields; a pin opens its record |
| Texts | Heading, Text, Callout, Divider, Spacer | |
| Images and media | Image, Photo gallery (enlarge on click), Carousel, Video (YouTube, Vimeo, .mp4), External content (URL, in a sandbox) | an image is an address or a file imported into the page (reduced to 1,280 px) |
| Navigation | Shortcut tiles, Buttons, Link list | each link is an address, or EBX data (dataspace, dataset, table, filter) opened in the current perspective; tiles can show the table's record count |
| | Search | a search box on a table: opens one of its explorers with the text typed, or the table with EBX's full-text search |
| Other modules | the blocks other modules registered | see [Blocks of other modules](#blocks-of-other-modules) |

The data of *Table records*, *Quality indicators* and record counts is read on the server, with the user's session:
access rules and hidden nodes apply, a user only sees what EBX lets them read. Reads are bounded (50 rows shown,
50,000 records scanned for a quality indicator).

## My tasks

The block lists the workflow work items waiting for the user who opens the page, as EBX's inbox does, through the public
workflow API and the user's own session: the items **allocated** to them (taken, or opened: *Mine*, *In progress*) and
those **offered** to one of their roles (*Offered*). Completed items and items in error are left out.

| Setting | Value |
|---|---|
| `show` | `all` (default), `mine` (allocated to me), `offered` (offered to my roles) |
| `pubs` | publication names of the workflows to keep; empty or absent: every workflow. The builder lists the published workflows |
| `sort` | `oldest` (default) or `newest`; tasks past their deadline always come first |
| `max` | rows, 1 to 50 (6 by default) |
| `summary` | counters on top: taken by me, offered, late (default `true`) |
| `showWf` | the request's name (the workflow instance's label) under each task (default `true`) |
| `showTotal`, `more` | the number of tasks in the title, the link to the inbox (both `true` by default) |
| `empty` | the text when nothing waits, per locale |

Each row shows the task's label, its request (or the workflow's label), who it is offered to, how long it has waited (since
it was started; for a task only offered, since its request last moved: EBX dates a work item when it is started), and
*Late* when its deadline has passed. A click opens EBX's inbox in the current perspective with that task: a task of the
user's is opened, a task offered to their roles is shown selected, and they take it there as they would in the inbox. The
block writes nothing.

A task of a sub-workflow is shown with the request of its parent. The tasks are read once per user and display, whatever the
number of *My tasks* blocks on the page, and kept like the other data of the page: given again until EBX writes in its
workflow tables (a task taken, completed, sent back or created anywhere), which is read from the last change of the tables
of the technical datasets `ebx-workflow-execution` / `execution` and `ebx-workflow-history` / `history` (product names,
not a documented contract). When they cannot be found the tasks are kept 15 seconds at most. At most 500 work items are
looked at per user: beyond, the counters cover those 500 and the block says so.

```json
"t1": {"type": "tasks", "frame": "panel", "title": {"en-US": "My tasks", "fr-FR": "Mes tâches"},
       "show": "all", "pubs": ["SupplierOnboarding"], "sort": "oldest", "max": 6, "summary": true}
```

## Start a request

Buttons (tiles, buttons or a list) that launch a published workflow, as the user who clicks, through the public workflow API.
A workflow is shown only to users EBX lets launch it (`isUserAuthorizedToLaunch`), and the server launches only a workflow a
*Start a request* block of the page offers, checking that right again. The user confirms first. When the new request's first
task is theirs (allocated to them or offered to one of their roles, looked for up to 4 seconds), the page opens it; otherwise
it says the request was sent. A workflow that needs input variables at its launch cannot be started from here (EBX refuses the
launch; the page says so).

| Setting | Value |
|---|---|
| `pubs` | publication names, in the order shown; empty: every workflow the user may launch (40 at most) |
| `style` | `tiles` (default), `buttons`, `list` |
| `desc` | the workflow's description under its name (default `true`) |

## Recent activity, Due dates, Chart, Suspects, Map

Each reads one table with the user's session, like *Table records*, and is kept until the table changes.

| Block | Settings |
|---|---|
| `recent` | `what` `changed` (default) or `created`; `who` `all` (default) or `me`; `days` 1-366 (7); `max` rows (8); `cols` up to 6 fields under each record. Read from EBX's record metadata (`update_time`, `creation_time`) by EBX SQL, newest first, 2,000 records looked at at most (the block says so beyond). Who changed it is the last user EBX recorded: after a workflow merged its work dataspace, that is the system user |
| `due` | `field` a date or date-and-time field (required); `days` ahead 0-3650 (30); `late` include dates already past (default `true`, counted on top); `pred` the block's own filter; `max`; `cols`. Soonest first |
| `chart` | `by` `value` (default: a `field` is required; `groups` 2-20 bars, the rest as *Others*; `chart` `bars` or `donut`) or `month` (`field` a date field, empty for the creation date; `months` 3-36, 12 by default; the chart ends this month, or later when records are dated later, such as start dates, keeping this month in view). 50,000 records counted at most (the block says so beyond). The answer is shared by users who see every record of the table, as for *Quality indicators* |
| `suspects` | the table Match and Merge matches; the count of the suspect pairs in its metadata dataset (`<dataset>_<table>_MDS`): `/root/Suspected` with Match and Merge 6.3, the rows of `/root/MatchingResult` whose `lastResult` is 1 with an older add-on (6.2), only when the user may read the business table AND that dataset; `label`, `tone`. A click opens those pairs, or, with `explorer` (the id of an explorer of the same table) and `tile` (the id of one of its tiles, for instance the one whose flag is the `suspects` computed value), that explorer opened on that tile |
| `map` | `lat`, `lng` (required) numbers or texts holding one; `sub` a field shown under the name; `max` 1-1000 records (300); `h` height. Records without coordinates are counted, not drawn. Tiles come from `tile.openstreetmap.org`: the reader's browser must reach it |

## Search

A search box on a table (`ds`, `dataset`, `table`). With `explorer` (the id of an explorer of that table, picked in the builder),
the text typed is handed to that explorer, which opens on it; without, the table opens with EBX's full-text search
(`osd:search`). `ph` and `btn` are the placeholder and the button, per locale. The block reads nothing on the server.

## Blocks of other modules

Another module can add blocks to the home pages. It implements `com.on.ebx.layout.runtime.HomeComponent` (shared runtime jar)
and registers it once with `HomeComponents.register("<module>.<block>", component)` (in `handleServiceRegistration`), then
unregisters it when it stops. The builder lists the registered blocks under *Other modules*; a page holds one as a block of
type `ext:<module>.<block>` with the settings the component describes (`designerSpec()`: `{"def": {…}, "spec": [controls]}`,
the controls of the built-in blocks).

```java
HomeComponents.register("crm.pipeline", new HomeComponent() {
  public String getLabel(Locale l) { return "Pipeline"; }
  public String render(Session s, JsonNode block, Locale l) { return "<p>…</p>"; } // escape every value
  public String designerSpec() { return "{\"def\":{\"stage\":\"OPEN\"},\"spec\":[{\"k\":\"text\",\"p\":\"stage\",\"l\":\"Stage\"}]}"; }
  public int cacheSeconds() { return 60; }
});
```

`render` runs in the reader's session and returns HTML inserted as it is: the module escapes every value, a `<script>` in it
does not run, links to EBX need `target="_top"`. Its answer is kept per reader for `cacheSeconds()` (0: each display). An
exception shows its message to page editors, nothing to other readers. A page naming a block no running module offers shows
nothing there (the builder and `homepage_validate` say so). Like the form components, the registry is in the runtime jar of the
server's `lib`: a server that still holds a runtime jar older than 1.32.0 offers no such block.

## Variants per role, personal pages

As for record forms (*Profiles and variants*):

- A page has a **standard version** and **variants**, in priority order, each given to roles. When the page opens, each
  user gets the first variant one of whose roles they hold, else the standard page: a page is assigned to a role with
  nothing for the user to build. In the builder, *Variant* in the top bar switches the version being edited; *+ New
  variant (copy)* copies the current one; *View as* a role opens the variant that role gets; the page settings list
  who gets which version.
- **Users can personalise their page** (option of the page): a *Personalise my page* button appears. Each user starts
  from the version they get, changes it in the same builder (without the page's settings, variants and audience), and
  saves their own page. *Back to the reference page* drops it. When the page has been saved since, the user is told
  that the reference page changed.

A component, a variant or a personal page reserved for roles is chosen on the server: what a user may not see never
reaches their browser. It is an organisation of the page, not a security: the data it shows is read with the user's
rights.

## Announcements

An **announcement** is a message shown at the top of a page for a period: *Maintenance on Saturday 8:00-12:00*, *The
supplier creation rules change on 1 March*. It is set once for the page and shows on every version of it: the standard
page, each variant and each user's personal page.

| Setting | Value |
|---|---|
| `id` | letters, digits, `-` `_` `.` (40 at most); unique in the page |
| `level` | `info` (blue), `warn` (orange), `alert` (red) |
| `head`, `text` | title and text (Markdown), one entry per locale; at least one of the two |
| `from`, `until` | `yyyy-MM-dd` or `yyyy-MM-ddTHH:mm`, in the time zone of the server (shown in the builder); `until` without a time is the end of that day; both optional |
| `roles` | the roles that see it, by name (`administrator` for administrators); none: everyone who sees the page |
| `dismiss` | `true` (default): a *Got it* button; the user does not see it again. `false`: shown until `until` |

In the builder: page settings, *Announcements*. The builder shows each one with its state (*scheduled*, *on display*,
*ended*); the canvas shows those on display for the version and the role being viewed. Through the MCP server:
`homepage_announce` adds or replaces one on a page or on every page at once (`code: "*"`), `homepage_unannounce` takes
it away.

*Got it* is recorded per user, page and announcement (`/root/HomePageRead`), on every page that carries the same
announcement (same `id`, title and text): one posted on every page is dismissed once. It holds on the next display,
also on another browser. An announcement given a new `id` shows again to everyone. At most 20 announcements
per page. An announcement is a home page feature: users who never open a home page do not see it.

## Through the MCP server

The Layout Designer's MCP server (`/ebx-layout-designer/rest/mcp`, administrators) reads and writes home pages:
`homepage_list`, `homepage_get`, `homepage_validate` (the same checks as a save, plus the tables, fields and filters
the blocks read, the settings of a *My tasks* block and the workflows it names), `homepage_put` (with `expected_version`, refused when someone saved in between),
`homepage_announce`, `homepage_unannounce`. Roles are names, as the directory has them; `homepage_announce` turns the
forms Data Services writes (`Badministrator`, `Beveryone`, `R<role>`) into names, and the checks warn about a role the
directory does not have. A save from the MCP server leaves users' personal pages as they are; they
are told that the reference page changed.

## Storage

Dataset `LayoutDesigner` (dataspace `LayoutDesigner`):

| Table | One row per | Key |
|---|---|---|
| `/root/HomePage` | page: `code` (the `hpPage` value), `label`, `isDefault`, `editors` (roles, comma-separated), `page` (JSON), `version`, `updatedBy`, `updatedOn` | `code` |
| `/root/UserHomePage` | user's own version of a page: `user`, `page` (code), `variant` it started from, `baseVersion`, `body` (JSON), `updatedOn` | `user`, `page` |
| `/root/HomePageRead` | announcement a user dismissed: `user`, `page` (code), `announcement` (id), `readOn` | `user`, `page`, `announcement` |

Writes go through the service with all privileges, after its own checks: an editor's role for a page, the session's
own user for a personal page.

### The page JSON

```json
{
  "v": 1,
  "personal": true,
  "settings": {"maxW": "full", "gap": "16", "bg": "#F8F6FA", "bgImg": "", "accent": ""},
  "announcements": [{"id": "maint-dec", "level": "warn", "head": {"en-US": "Maintenance on Saturday", "fr-FR": "Maintenance samedi"},
                     "text": {"en-US": "ON EBX is unavailable from 8:00 to 12:00."}, "from": "2026-12-01", "until": "2026-12-05T12:00",
                     "roles": [], "dismiss": true}],
  "rows": [{"id": "r1", "cols": 2, "ratio": "21", "al": "stretch", "bg": "paper", "pad": "m", "c": [["b1"], ["b2"]]}],
  "blocks": {
    "b1": {"type": "records", "frame": "panel", "title": {"fr-FR": "Parcs", "en-US": "Sites"},
           "ds": "Asset", "dataset": "Assets", "table": "/root/Asset", "pred": "", "view": "",
           "cols": ["./AssetName", "./Status"], "sort": "./AssetName", "max": 6, "style": "list"},
    "b2": {"type": "quality", "frame": "panel", "ds": "Asset", "dataset": "Assets", "table": "/root/Asset",
           "cfields": ["./AssetName", "./CountryId"], "group": "./Status", "chart": "donut", "validation": true}
  },
  "variants": [
    {"id": "v1", "name": {"fr-FR": "Data stewards"}, "roles": ["Steward"], "settings": {}, "rows": [], "blocks": {}}
  ]
}
```

Block ids are unique across the standard page and its variants. `announcements` belong to the page, never to a variant. Every component takes `frame` (`none`, `card`,
`panel`, `tone`), `title`, `note`, `tone`, `align`, `pad`, `bg`, `minH`, `roles` and `mob`. A complete page:
[examples/home-page-assets.json](examples/home-page-assets.json).

## What a user sees of EBX data, and what it costs

A block that reads a table (records, quality indicators, a count on a tile or a key figure) reads it on the server with
the session of the user who opens the page:

- a dataspace, a dataset or a **table** the user may not see: the block says *You may not see this data*, and nothing
  else (not the name of what is missing);
- a **field** the user may not see is left out: no column, no completeness, no breakdown by it, and it is not offered in
  the pickers of the builder. When an access rule hides a field on some records only, the cell is empty on those
  records and they are not counted in the completeness of that field;
- **records** hidden by an access rule are not read; a filter on a field the user may not see is refused by EBX (the
  block shows an error, a count shows *!*);
- a foreign key shows the label of its record when the user may see that record, else the key.

Why a block failed (a dataspace that does not exist, a wrong predicate) is told to the page's editors only; the other
users read *This data is not available for now*, and the reason is in the kernel log.

What a block read is kept for a short time, and given back while the table has not changed:
`-Debx.layoutDesigner.homePage.cacheSeconds` (60 by default, 0 keeps nothing, read at each display). A change in the
table shows at the next display; a change of permissions, or of a label in a linked table, within that time. EBX draws
a page with two requests when it opens: without this, everything would be read twice.

- **Record lists** are kept per user.
- **Quality indicators and counts** are kept per user, except for the users EBX shows *every* record of the table (it
  counts them with the user's session and without, and finds the same number): those who are also denied the same
  fields of the table share one computation, as the explorer shares its answers. A hundred such users opening their
  page cost one scan of the table, not a hundred. The computation applies the record-by-record checks of the user who
  makes it: an access rule that would hide a field on some records to one of these users and not to another is not
  told apart.
- Users who ask for the same thing **at the same time** (the two requests of a page, everyone opening their page at
  nine) wait for one computation, even with the cache at 0.
- The blocks of a page are read **at the same time** on a pool of their own, never on the explorer's:
  `-Debx.layoutDesigner.homePage.threads` (half the processors, between 2 and 4; 1 = one after the other; read once),
  `-Debx.layoutDesigner.homePage.parallel=false` reads them one after the other.
- **Quality indicators** scan up to 50,000 records of the table (the block says how many when the table has more).
- **The validation figures** (records in error, errors, warnings) ask EBX for the validation report of the table, which
  validates the table again and is by far the costly part: it takes as long as the rules of the table take. The report is read once per table (not per user) for the
  cache's time. EBX keeps about 1,000 messages in a report: on a table with more, the block marks the errors, warnings and
  records in error *at least* and the compliance *at most*, and says why under the indicators. A message EBX reports on
  the table (a unique key, a table rule) counts the records it names. Leave *validation* off on a table whose validation
  is slow.
- The builder's material (every variant, the list of pages, the roles, the catalogue of tables) is read when an editor
  opens the builder, not each time they look at the page. The catalogue lists at most 120 dataspaces.

## Limits

- An imported image is kept in the page: Tomcat refuses form posts over 2 MB by default, and the builder warns before.
  Prefer an address for large images.
- External content: sites that refuse to be shown inside another page (`X-Frame-Options`) stay blank; the component
  offers an *Open* link.
- A published view gives the columns and sort; its filter is not applied (the block has its own XPath filter).
