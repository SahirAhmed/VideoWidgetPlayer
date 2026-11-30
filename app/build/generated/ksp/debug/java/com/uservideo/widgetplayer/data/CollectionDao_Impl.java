package com.uservideo.widgetplayer.data;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityDeletionOrUpdateAdapter;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Long;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class CollectionDao_Impl implements CollectionDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<CollectionEntity> __insertionAdapterOfCollectionEntity;

  private final EntityDeletionOrUpdateAdapter<CollectionEntity> __deletionAdapterOfCollectionEntity;

  private final EntityDeletionOrUpdateAdapter<CollectionEntity> __updateAdapterOfCollectionEntity;

  public CollectionDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfCollectionEntity = new EntityInsertionAdapter<CollectionEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR ABORT INTO `collections` (`id`,`name`,`color`,`iconName`,`isRandomOrder`,`isRestrictionEnabled`,`restrictedApps`,`restrictionDurationMinutes`,`sortOrder`,`createdAt`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final CollectionEntity entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, entity.getName());
        statement.bindLong(3, entity.getColor());
        statement.bindString(4, entity.getIconName());
        final int _tmp = entity.isRandomOrder() ? 1 : 0;
        statement.bindLong(5, _tmp);
        final int _tmp_1 = entity.isRestrictionEnabled() ? 1 : 0;
        statement.bindLong(6, _tmp_1);
        statement.bindString(7, entity.getRestrictedApps());
        statement.bindLong(8, entity.getRestrictionDurationMinutes());
        statement.bindLong(9, entity.getSortOrder());
        statement.bindLong(10, entity.getCreatedAt());
      }
    };
    this.__deletionAdapterOfCollectionEntity = new EntityDeletionOrUpdateAdapter<CollectionEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "DELETE FROM `collections` WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final CollectionEntity entity) {
        statement.bindLong(1, entity.getId());
      }
    };
    this.__updateAdapterOfCollectionEntity = new EntityDeletionOrUpdateAdapter<CollectionEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "UPDATE OR ABORT `collections` SET `id` = ?,`name` = ?,`color` = ?,`iconName` = ?,`isRandomOrder` = ?,`isRestrictionEnabled` = ?,`restrictedApps` = ?,`restrictionDurationMinutes` = ?,`sortOrder` = ?,`createdAt` = ? WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final CollectionEntity entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, entity.getName());
        statement.bindLong(3, entity.getColor());
        statement.bindString(4, entity.getIconName());
        final int _tmp = entity.isRandomOrder() ? 1 : 0;
        statement.bindLong(5, _tmp);
        final int _tmp_1 = entity.isRestrictionEnabled() ? 1 : 0;
        statement.bindLong(6, _tmp_1);
        statement.bindString(7, entity.getRestrictedApps());
        statement.bindLong(8, entity.getRestrictionDurationMinutes());
        statement.bindLong(9, entity.getSortOrder());
        statement.bindLong(10, entity.getCreatedAt());
        statement.bindLong(11, entity.getId());
      }
    };
  }

  @Override
  public Object insert(final CollectionEntity collection,
      final Continuation<? super Long> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Long>() {
      @Override
      @NonNull
      public Long call() throws Exception {
        __db.beginTransaction();
        try {
          final Long _result = __insertionAdapterOfCollectionEntity.insertAndReturnId(collection);
          __db.setTransactionSuccessful();
          return _result;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object delete(final CollectionEntity collection,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __deletionAdapterOfCollectionEntity.handle(collection);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object update(final CollectionEntity collection,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __updateAdapterOfCollectionEntity.handle(collection);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<CollectionEntity>> getAll() {
    final String _sql = "SELECT * FROM collections ORDER BY sortOrder ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"collections"}, new Callable<List<CollectionEntity>>() {
      @Override
      @NonNull
      public List<CollectionEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfName = CursorUtil.getColumnIndexOrThrow(_cursor, "name");
          final int _cursorIndexOfColor = CursorUtil.getColumnIndexOrThrow(_cursor, "color");
          final int _cursorIndexOfIconName = CursorUtil.getColumnIndexOrThrow(_cursor, "iconName");
          final int _cursorIndexOfIsRandomOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "isRandomOrder");
          final int _cursorIndexOfIsRestrictionEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "isRestrictionEnabled");
          final int _cursorIndexOfRestrictedApps = CursorUtil.getColumnIndexOrThrow(_cursor, "restrictedApps");
          final int _cursorIndexOfRestrictionDurationMinutes = CursorUtil.getColumnIndexOrThrow(_cursor, "restrictionDurationMinutes");
          final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final List<CollectionEntity> _result = new ArrayList<CollectionEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final CollectionEntity _item;
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final String _tmpName;
            _tmpName = _cursor.getString(_cursorIndexOfName);
            final int _tmpColor;
            _tmpColor = _cursor.getInt(_cursorIndexOfColor);
            final String _tmpIconName;
            _tmpIconName = _cursor.getString(_cursorIndexOfIconName);
            final boolean _tmpIsRandomOrder;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsRandomOrder);
            _tmpIsRandomOrder = _tmp != 0;
            final boolean _tmpIsRestrictionEnabled;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsRestrictionEnabled);
            _tmpIsRestrictionEnabled = _tmp_1 != 0;
            final String _tmpRestrictedApps;
            _tmpRestrictedApps = _cursor.getString(_cursorIndexOfRestrictedApps);
            final int _tmpRestrictionDurationMinutes;
            _tmpRestrictionDurationMinutes = _cursor.getInt(_cursorIndexOfRestrictionDurationMinutes);
            final int _tmpSortOrder;
            _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _item = new CollectionEntity(_tmpId,_tmpName,_tmpColor,_tmpIconName,_tmpIsRandomOrder,_tmpIsRestrictionEnabled,_tmpRestrictedApps,_tmpRestrictionDurationMinutes,_tmpSortOrder,_tmpCreatedAt);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getById(final long id, final Continuation<? super CollectionEntity> $completion) {
    final String _sql = "SELECT * FROM collections WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<CollectionEntity>() {
      @Override
      @Nullable
      public CollectionEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfName = CursorUtil.getColumnIndexOrThrow(_cursor, "name");
          final int _cursorIndexOfColor = CursorUtil.getColumnIndexOrThrow(_cursor, "color");
          final int _cursorIndexOfIconName = CursorUtil.getColumnIndexOrThrow(_cursor, "iconName");
          final int _cursorIndexOfIsRandomOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "isRandomOrder");
          final int _cursorIndexOfIsRestrictionEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "isRestrictionEnabled");
          final int _cursorIndexOfRestrictedApps = CursorUtil.getColumnIndexOrThrow(_cursor, "restrictedApps");
          final int _cursorIndexOfRestrictionDurationMinutes = CursorUtil.getColumnIndexOrThrow(_cursor, "restrictionDurationMinutes");
          final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final CollectionEntity _result;
          if (_cursor.moveToFirst()) {
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final String _tmpName;
            _tmpName = _cursor.getString(_cursorIndexOfName);
            final int _tmpColor;
            _tmpColor = _cursor.getInt(_cursorIndexOfColor);
            final String _tmpIconName;
            _tmpIconName = _cursor.getString(_cursorIndexOfIconName);
            final boolean _tmpIsRandomOrder;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsRandomOrder);
            _tmpIsRandomOrder = _tmp != 0;
            final boolean _tmpIsRestrictionEnabled;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsRestrictionEnabled);
            _tmpIsRestrictionEnabled = _tmp_1 != 0;
            final String _tmpRestrictedApps;
            _tmpRestrictedApps = _cursor.getString(_cursorIndexOfRestrictedApps);
            final int _tmpRestrictionDurationMinutes;
            _tmpRestrictionDurationMinutes = _cursor.getInt(_cursorIndexOfRestrictionDurationMinutes);
            final int _tmpSortOrder;
            _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            _result = new CollectionEntity(_tmpId,_tmpName,_tmpColor,_tmpIconName,_tmpIsRandomOrder,_tmpIsRestrictionEnabled,_tmpRestrictedApps,_tmpRestrictionDurationMinutes,_tmpSortOrder,_tmpCreatedAt);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
