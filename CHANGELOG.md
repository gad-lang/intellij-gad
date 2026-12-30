# Changelog

## Unreleased

- **Syntax highlighting** (shared `gad-textmate` grammar), for the latest Gad and
  Gadx:
  - the types of a signature: what a function returns (`func(…) <T?>`,
    `<tb? Table, p Point>`), a header as a type (`Rows := <(…) <…>>`) and the
    builtin types (`int`, `str`, `any`, …);
  - `new(…)`, a value of the type of where it is;
  - Gadx: a directive, a `~` line or a component call goes on to where its
    brackets close, so the params of a signature over several lines are no
    longer read as tags; `name := value` is a variable, not a tag.
  - the inline checks (`= EXPR`, `<<<` … `>>>`), `end` in an index (`a[end]`)
    and a keyword where only a name may be (`x.if`, `{if: 1}`).
- **About** page: the version, commit and build time shown are those of the
  installed build (they stayed the ones of the first build of the checkout).

## 0.1.1-rc.3

- **Syntax highlighting**: `class`, `mixin` and `interface` are highlighted as
  keywords only in declaration position (`class [Name] {`, `mixin [Name] {`,
  `interface {`/`[`/`Name {`). They are contextual keywords — plain identifiers
  everywhere else — so using them as parameter names, selectors or dict keys
  (`fn(class)`, `x.mixin`, `{interface: 1}`) no longer mis-highlights them.
  (Shared `gad-textmate` grammar.)

## 0.1.1-rc.2

Keeps the plugin in step with recent Gad language features.

- **Structure view**: marker types declared with `type Name { … }` are now
  recognized and shown with their own icon, listing their fields, `props`,
  methods and `call(…)` factory (via the updated `gad symbols`).
- **Syntax highlighting**: the shared grammar now highlights the `StaticType`
  builtin alongside `Class` / `Mixin`.
- Highlighting, completion and the Gad Doc panel work with the new language
  syntax added in this cycle:
  - `type<X>` / `type<X|Y>` **meta-type** parameters (dispatch on a type value).
  - marker `type Name { … }` types and the `const Name = type { … }` form.
  - `gad.transform(…)` mapped transforms and the `t.raises(…)` test assertion.
  - `match` without a subject (`match { … }`), mixable `: value` / `{ block }`
    arms, and `;`/newline arm separators.

## 0.1.1-rc.1

- Structure view (`gad symbols`), Gad Doc auto-refresh on file switch.
