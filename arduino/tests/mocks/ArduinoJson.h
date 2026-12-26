#ifndef MOCK_ARDUINOJSON_H
#define MOCK_ARDUINOJSON_H

#include "Arduino.h"
#include <iomanip>
#include <memory>
#include <sstream>
#include <string>
#include <utility>
#include <vector>

class JsonObject;
class JsonArray;

struct JsonValue {
  enum Type { INT, DOUBLE, OBJECT, ARRAY };
  Type type = INT;
  long intVal = 0;
  double doubleVal = 0.0;
  std::unique_ptr<JsonObject> objVal;
  std::unique_ptr<JsonArray> arrVal;
};

class JsonObject {
 public:
  class FieldProxy {
   public:
    FieldProxy(JsonObject& parent, std::string key) : parent_(parent), key_(std::move(key)) {}
    FieldProxy& operator=(int v) {
      auto val = std::make_unique<JsonValue>();
      val->type = JsonValue::INT;
      val->intVal = v;
      parent_.set(key_, std::move(val));
      return *this;
    }
    FieldProxy& operator=(double v) {
      auto val = std::make_unique<JsonValue>();
      val->type = JsonValue::DOUBLE;
      val->doubleVal = v;
      parent_.set(key_, std::move(val));
      return *this;
    }

   private:
    JsonObject& parent_;
    std::string key_;
  };

  FieldProxy operator[](const char* key) { return FieldProxy(*this, key); }

  JsonArray& createNestedArray(const char* key);

  void printTo(MockSerial& out) const {
    std::ostringstream oss;
    serialize(oss);
    out.print(oss.str());
  }

  void serialize(std::ostringstream& oss) const;

 private:
  void set(const std::string& key, std::unique_ptr<JsonValue> val) {
    for (auto& kv : fields_) {
      if (kv.first == key) {
        kv.second = std::move(val);
        return;
      }
    }
    fields_.emplace_back(key, std::move(val));
  }

  std::vector<std::pair<std::string, std::unique_ptr<JsonValue>>> fields_;
};

class JsonArray {
 public:
  JsonObject& createNestedObject() {
    auto obj = std::make_unique<JsonObject>();
    JsonObject* ptr = obj.get();
    items_.push_back(std::move(obj));
    return *ptr;
  }

  void serialize(std::ostringstream& oss) const {
    oss << "[";
    for (size_t i = 0; i < items_.size(); ++i) {
      if (i > 0) oss << ",";
      items_[i]->serialize(oss);
    }
    oss << "]";
  }

 private:
  std::vector<std::unique_ptr<JsonObject>> items_;
};

inline JsonArray& JsonObject::createNestedArray(const char* key) {
  auto val = std::make_unique<JsonValue>();
  val->type = JsonValue::ARRAY;
  val->arrVal = std::make_unique<JsonArray>();
  JsonArray* ptr = val->arrVal.get();
  set(key, std::move(val));
  return *ptr;
}

inline void JsonObject::serialize(std::ostringstream& oss) const {
  oss << "{";
  for (size_t i = 0; i < fields_.size(); ++i) {
    if (i > 0) oss << ",";
    oss << "\"" << fields_[i].first << "\":";
    const auto& v = fields_[i].second;
    if (v->type == JsonValue::INT) {
      oss << v->intVal;
    } else if (v->type == JsonValue::DOUBLE) {
      oss << std::fixed << std::setprecision(4) << v->doubleVal;
    } else if (v->type == JsonValue::ARRAY) {
      v->arrVal->serialize(oss);
    } else if (v->type == JsonValue::OBJECT) {
      v->objVal->serialize(oss);
    }
  }
  oss << "}";
}

template <size_t CAPACITY>
class StaticJsonBuffer {
 public:
  JsonObject& createObject() {
    root_ = std::make_unique<JsonObject>();
    return *root_;
  }

 private:
  std::unique_ptr<JsonObject> root_;
};

#endif  // MOCK_ARDUINOJSON_H
