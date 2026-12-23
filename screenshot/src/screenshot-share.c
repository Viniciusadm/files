#include "config.h"

#include "screenshot-share.h"

#include <glib/gi18n.h>
#include <string.h>

typedef struct
{
  GFile *file;
  GFileIOStream *stream;
} TemporaryImage;

static void
temporary_image_free (TemporaryImage *image)
{
  g_object_unref (image->stream);
  g_file_delete (image->file, NULL, NULL);
  g_object_unref (image->file);
  g_free (image);
}

static gchar *
find_relay (void)
{
  const gchar *configured = g_getenv ("RELAY_BIN");
  gchar *found;

  if (configured != NULL && *configured != '\0')
    return g_strdup (configured);

  found = g_find_program_in_path ("relay");
  if (found != NULL)
    return found;

  return g_build_filename (g_get_home_dir (), ".local", "bin", "relay", NULL);
}

static gchar *
build_public_name (void)
{
  g_autoptr(GDateTime) now = g_date_time_new_now_local ();
  g_autofree gchar *timestamp = g_date_time_format (now, "%Y-%m-%d %H-%M-%S");

  return g_strdup_printf (_("Screenshot from %s.%s"), timestamp, "png");
}

static gchar *
extract_message (const gchar *output)
{
  g_auto(GStrv) lines = g_strsplit (output != NULL ? output : "", "\n", -1);
  const gchar *first = NULL;
  guint i;

  for (i = 0; lines[i] != NULL; i++)
    {
      const gchar *line = g_strstrip (lines[i]);

      if (g_str_has_prefix (line, "✗ "))
        return g_strdup (line + strlen ("✗ "));

      if (first == NULL && *line != '\0')
        first = line;
    }

  return g_strdup (first != NULL ? first : _("The relay command failed."));
}

static void
relay_ready_cb (GObject      *source,
                GAsyncResult *result,
                gpointer      user_data)
{
  g_autoptr(GTask) task = user_data;
  g_autofree gchar *output = NULL;
  g_autofree gchar *message = NULL;
  GError *error = NULL;

  if (!g_subprocess_communicate_utf8_finish (G_SUBPROCESS (source), result, NULL, &output, &error))
    {
      g_task_return_error (task, error);
      return;
    }

  if (g_subprocess_get_successful (G_SUBPROCESS (source)))
    {
      g_task_return_boolean (task, TRUE);
      return;
    }

  message = extract_message (output);
  g_task_return_new_error (task, G_IO_ERROR, G_IO_ERROR_FAILED, "%s", message);
}

static void
image_ready_cb (GObject      *source,
                GAsyncResult *result,
                gpointer      user_data)
{
  g_autoptr(GTask) task = user_data;
  g_autoptr(GSubprocess) process = NULL;
  TemporaryImage *image = g_task_get_task_data (task);
  g_autofree gchar *relay = NULL;
  g_autofree gchar *name = NULL;
  GError *error = NULL;

  if (!gdk_pixbuf_save_to_stream_finish (result, &error) ||
      !g_io_stream_close (G_IO_STREAM (image->stream), NULL, &error))
    {
      g_task_return_error (task, error);
      return;
    }

  relay = find_relay ();
  name = build_public_name ();
  process = g_subprocess_new (G_SUBPROCESS_FLAGS_STDOUT_SILENCE | G_SUBPROCESS_FLAGS_STDERR_PIPE,
                              &error,
                              relay, "share", "--name", name, "--",
                              g_file_peek_path (image->file),
                              NULL);
  if (process == NULL)
    {
      g_task_return_new_error (task, G_IO_ERROR, G_IO_ERROR_NOT_FOUND,
                               _("Could not run the relay command: %s"), error->message);
      g_error_free (error);
      return;
    }

  g_subprocess_communicate_utf8_async (process, NULL, NULL, relay_ready_cb, g_steal_pointer (&task));
}

void
screenshot_share_async (GdkPixbuf           *screenshot,
                        GAsyncReadyCallback  callback,
                        gpointer             user_data)
{
  g_autoptr(GTask) task = g_task_new (screenshot, NULL, callback, user_data);
  GFileIOStream *stream = NULL;
  TemporaryImage *image;
  GFile *file;
  GError *error = NULL;

  file = g_file_new_tmp ("relay-screenshot-XXXXXX.png", &stream, &error);
  if (file == NULL)
    {
      g_task_return_error (task, error);
      return;
    }

  image = g_new0 (TemporaryImage, 1);
  image->file = file;
  image->stream = stream;
  g_task_set_task_data (task, image, (GDestroyNotify) temporary_image_free);

  gdk_pixbuf_save_to_stream_async (screenshot,
                                   g_io_stream_get_output_stream (G_IO_STREAM (stream)),
                                   "png", NULL,
                                   image_ready_cb, g_steal_pointer (&task),
                                   "tEXt::Software", "relay-screenshot",
                                   NULL);
}

gboolean
screenshot_share_finish (GAsyncResult  *result,
                         GError       **error)
{
  return g_task_propagate_boolean (G_TASK (result), error);
}
