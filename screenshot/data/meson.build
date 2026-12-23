gnome = import('gnome')

paths_conf = configuration_data()
paths_conf.set('bindir', gnome_screenshot_bindir)

desktop_file = i18n.merge_file(
  type: 'desktop',
  input: configure_file(
    input: 'com.relay.Screenshot.desktop.in.in',
    output: 'com.relay.Screenshot.desktop.in',
    configuration: paths_conf
  ),
  output: 'com.relay.Screenshot.desktop',
  po_dir: join_paths(meson.current_source_dir(), '../po'),
  install: true,
  install_dir: gnome_screenshot_appsdir
)

# Validate Desktop file
desktop_file_validate = find_program('desktop-file-validate', required: false)
if desktop_file_validate.found()
  test(
    'validate-desktop',
    desktop_file_validate,
    args: [
      desktop_file.full_path()
    ]
  )
endif

install_data(
  'com.relay.screenshot.gschema.xml',
  install_dir: gnome_screenshot_schemadir
)

glib_compile_schemas = find_program('glib-compile-schemas', required: false)
# Validata GSchema
if glib_compile_schemas.found()
  test(
    'validate-gschema',
    glib_compile_schemas,
    args: [
      '--strict',
      '--dry-run',
      meson.current_source_dir()
    ]
  )
endif

resources = gnome.compile_resources(
  'screenshot-resources',
  'com.relay.Screenshot.gresource.xml',
  source_dir: '.',
  c_name: 'screenshot'
)

install_data(
  'relay-screenshot.1',
  install_dir: join_paths(get_option('mandir'), 'man1')
)

subdir('icons')
